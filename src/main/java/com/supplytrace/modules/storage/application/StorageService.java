package com.supplytrace.modules.storage.application;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.storage.api.StorageDtos.*;
import com.supplytrace.modules.storage.domain.FileObject;
import com.supplytrace.modules.storage.infrastructure.FileObjectRepository;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.Pageables;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Service
@RequiredArgsConstructor
public class StorageService {
  private final S3Client s3;
  private final S3Presigner presigner;
  private final FileObjectRepository files;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;

  @Value("${app.storage.bucket}")
  private String bucket;

  @Transactional
  public Upload presign(UUID company, UploadRequest input) {
    String mime = input.contentType().toLowerCase(Locale.ROOT);
    long max =
        mime.equals("application/pdf")
            ? 10 * 1024 * 1024L
            : Set.of("image/jpeg", "image/png", "image/webp").contains(mime) ? 5 * 1024 * 1024L : 0;
    if (input.sizeBytes() > max || max == 0)
      throw new BusinessRuleException(
          "Only JPEG/PNG/WEBP up to 5 MB or PDF up to 10 MB is allowed.");
    String name = input.filename().replaceAll("[^\\p{L}\\p{N}._-]", "_");
    if (name.isBlank()) name = "upload";
    var f =
        files.saveAndFlush(
            new FileObject(company, name, mime, input.sizeBytes(), actors.current().userId()));
    var req =
        PutObjectRequest.builder()
            .bucket(bucket)
            .key(f.getObjectKey())
            .contentType(mime)
            .contentLength(input.sizeBytes())
            .build();
    String url =
        presigner
            .presignPutObject(
                b -> b.signatureDuration(Duration.ofMinutes(10)).putObjectRequest(req))
            .url()
            .toString();
    audit.record(
        actors.current().userId(),
        company,
        null,
        "FILE_UPLOAD_REQUESTED",
        "FILE",
        f.getId(),
        Map.of());
    return new Upload(f.getId(), url, Instant.now().plusSeconds(600), Map.of("Content-Type", mime));
  }

  @Transactional
  public Upload presignPersonalImage(UploadRequest input) {
    String mime = input.contentType().toLowerCase(Locale.ROOT);
    if (!Set.of("image/jpeg", "image/png", "image/webp").contains(mime)
        || input.sizeBytes() > 5 * 1024 * 1024L)
      throw new BusinessRuleException("Only JPEG/PNG/WEBP images up to 5 MB are allowed.");
    String name = input.filename().replaceAll("[^\\p{L}\\p{N}._-]", "_");
    if (name.isBlank()) name = "upload";
    UUID userId = actors.current().userId();
    var f = files.saveAndFlush(new FileObject(null, name, mime, input.sizeBytes(), userId));
    var req =
        PutObjectRequest.builder()
            .bucket(bucket)
            .key(f.getObjectKey())
            .contentType(mime)
            .contentLength(input.sizeBytes())
            .build();
    String url =
        presigner
            .presignPutObject(
                b -> b.signatureDuration(Duration.ofMinutes(10)).putObjectRequest(req))
            .url()
            .toString();
    audit.record(userId, null, null, "FILE_UPLOAD_REQUESTED", "FILE", f.getId(), Map.of());
    return new Upload(f.getId(), url, Instant.now().plusSeconds(600), Map.of("Content-Type", mime));
  }

  @Transactional
  public FileView verify(UUID company, UUID id) {
    var f =
        files
            .lock(id)
            .filter(x -> Objects.equals(x.getOwnerCompanyId(), company))
            .orElseThrow(this::missing);
    return verifyLocked(f, company);
  }

  @Transactional
  public FileView verifyPersonal(UUID id) {
    UUID userId = actors.current().userId();
    var f =
        files
            .lock(id)
            .filter(
                x ->
                    x.getOwnerCompanyId() == null && Objects.equals(x.getUploadedBy(), userId))
            .orElseThrow(
                () -> new ResourceNotFoundException("File was not found for this account."));
    return verifyLocked(f, null);
  }

  private FileView verifyLocked(FileObject f, UUID auditCompanyId) {
    UUID id = f.getId();
    if (f.getStatus().equals("AVAILABLE")) return view(f);
    if (!f.getStatus().equals("PENDING"))
      throw new ConflictException("File cannot be verified in this status.");
    try {
      var h = s3.headObject(b -> b.bucket(bucket).key(f.getObjectKey()));
      if (h.contentLength() != f.getSizeBytes()
          || !f.getContentType().equalsIgnoreCase(h.contentType()))
        throw new BusinessRuleException(
            "Object size or MIME does not match the upload declaration.");
      byte[] prefix =
          s3.getObjectAsBytes(
                  b -> b.bucket(bucket).key(f.getObjectKey()).ifMatch(h.eTag()).range("bytes=0-15"))
              .asByteArray();
      if (!magic(f.getContentType(), prefix))
        throw new BusinessRuleException("File signature does not match MIME.");
      // Freeze a verified copy: the outstanding presigned PUT must never mutate an AVAILABLE file.
      String key = f.getObjectKey() + ".verified";
      var copy =
          s3.copyObject(
              b ->
                  b.bucket(bucket)
                      .key(key)
                      .sourceBucket(bucket)
                      .sourceKey(f.getObjectKey())
                      .copySourceIfMatch(h.eTag()));
      f.available(key, copy.copyObjectResult().eTag());
      audit.record(
          actors.current().userId(), auditCompanyId, null, "FILE_VERIFIED", "FILE", id, Map.of());
      return view(f);
    } catch (S3Exception ex) {
      throw new BusinessRuleException(
          "Uploaded object is missing, changed or unavailable; retry verification.");
    }
  }

  @Transactional(readOnly = true)
  public Download download(UUID company, UUID id, String disposition) {
    Pageables.allowed(disposition, "disposition", "inline", "attachment");
    var f = requireAvailableFile(id, company, "");
    boolean inline =
        "inline".equals(disposition)
            && ("application/pdf".equals(f.contentType()) || f.contentType().startsWith("image/"));
    var contentDisposition = inline ? ContentDisposition.inline() : ContentDisposition.attachment();
    if ("application/pdf".equals(f.contentType())) {
      // The verified storage key ends in .verified and is not a download filename.
      String stem = f.originalName().replaceFirst("(?i)(?:\\.pdf)+$", "");
      contentDisposition.filename(
          (stem.isBlank() ? "document" : stem) + ".pdf", StandardCharsets.UTF_8);
    }
    var request =
        GetObjectRequest.builder()
            .bucket(bucket)
            .key(f.objectKey())
            .responseContentDisposition(contentDisposition.build().toString());
    if (inline) request.responseContentType(f.contentType());
    String url =
        presigner
            .presignGetObject(
                b -> b.signatureDuration(Duration.ofMinutes(5)).getObjectRequest(request.build()))
            .url()
            .toString();
    return new Download(id, url, Instant.now().plusSeconds(300));
  }

  @Transactional(readOnly = true)
  public FileRef requireOwnedFile(UUID id, UUID company) {
    var f = files.findByIdAndOwnerCompanyId(id, company).orElseThrow(this::missing);
    return reference(f);
  }

  @Transactional(readOnly = true)
  public FileRef requireAvailableFile(UUID id, UUID company, String prefix) {
    var f = files.findByIdAndOwnerCompanyId(id, company).orElseThrow(this::missing);
    if (!"AVAILABLE".equals(f.getStatus()) || !f.getContentType().startsWith(prefix))
      throw new BusinessRuleException("File must be verified and have the required content type.");
    return reference(f);
  }

  @Transactional(readOnly = true)
  public FileRef requirePersonalAvailableImage(UUID id, UUID userId) {
    var f =
        files
            .findByIdAndOwnerCompanyIdIsNullAndUploadedBy(id, userId)
            .orElseThrow(
                () -> new ResourceNotFoundException("File was not found for this account."));
    if (!"AVAILABLE".equals(f.getStatus()) || !f.getContentType().startsWith("image/"))
      throw new BusinessRuleException("File must be a verified image.");
    return reference(f);
  }

  private String signInline(FileObject f, Duration ttl) {
    var request =
        GetObjectRequest.builder()
            .bucket(bucket)
            .key(f.getObjectKey())
            .responseContentDisposition(ContentDisposition.inline().build().toString())
            .responseContentType(f.getContentType())
            .build();
    return presigner
        .presignGetObject(b -> b.signatureDuration(ttl).getObjectRequest(request))
        .url()
        .toString();
  }

  @Transactional(readOnly = true)
  public String presignInlineImage(UUID fileId, Duration ttl) {
    if (fileId == null) return null;
    return files
        .findById(fileId)
        .filter(f -> "AVAILABLE".equals(f.getStatus()) && f.getContentType().startsWith("image/"))
        .map(f -> signInline(f, ttl))
        .orElse(null);
  }

  @Transactional(readOnly = true)
  public Map<UUID, String> presignInlineImages(Collection<UUID> fileIds, Duration ttl) {
    if (fileIds == null || fileIds.isEmpty()) return Collections.emptyMap();
    var distinct = fileIds.stream().filter(Objects::nonNull).distinct().toList();
    if (distinct.isEmpty()) return Collections.emptyMap();
    Map<UUID, String> urls = new HashMap<>();
    for (var f : files.findAllById(distinct)) {
      if ("AVAILABLE".equals(f.getStatus()) && f.getContentType().startsWith("image/")) {
        urls.put(f.getId(), signInline(f, ttl));
      }
    }
    return urls;
  }

  @Transactional(readOnly = true)
  public ImageContent readVerifiedImage(UUID fileId) {
    var f =
        files
            .findById(fileId)
            .orElseThrow(() -> new ResourceNotFoundException("Image was not found."));
    if (!"AVAILABLE".equals(f.getStatus())
        || !f.getContentType().startsWith("image/")
        || f.getSizeBytes() > 5 * 1024 * 1024L)
      throw new BusinessRuleException("Image is unavailable or too large.");
    try (var stream =
        s3.getObject(b -> b.bucket(bucket).key(f.getObjectKey()).ifMatch(f.getChecksum()))) {
      byte[] data = stream.readNBytes((int) f.getSizeBytes() + 1);
      if (data.length != f.getSizeBytes())
        throw new BusinessRuleException("Stored object size changed.");
      return new ImageContent(f.getContentType(), data);
    } catch (java.io.IOException | S3Exception ex) {
      throw new BusinessRuleException("Stored object could not be read.");
    }
  }

  private FileRef reference(FileObject f) {
    return new FileRef(
        f.getId(),
        f.getOwnerCompanyId(),
        f.getObjectKey(),
        f.getOriginalName(),
        f.getContentType(),
        f.getSizeBytes(),
        f.getChecksum());
  }

  @Transactional(readOnly = true)
  public PdfContent readVerifiedPdf(UUID fileId, UUID ownerCompanyId) {
    var ref = requireAvailableFile(fileId, ownerCompanyId, "application/pdf");
    if (ref.sizeBytes() > 10 * 1024 * 1024L)
      throw new BusinessRuleException("File is unavailable or too large.");
    try (var stream =
        s3.getObject(b -> b.bucket(bucket).key(ref.objectKey()).ifMatch(ref.checksum()))) {
      byte[] data = stream.readNBytes((int) ref.sizeBytes() + 1);
      if (data.length != ref.sizeBytes())
        throw new BusinessRuleException("Stored object size changed.");
      String stem = ref.originalName().replaceFirst("(?i)(?:\\.pdf)+$", "");
      return new PdfContent((stem.isBlank() ? "document" : stem) + ".pdf", data);
    } catch (java.io.IOException | S3Exception ex) {
      throw new BusinessRuleException("Stored object could not be read.");
    }
  }

  @Transactional(readOnly = true)
  public byte[] readBytes(UUID id) {
    var f = files.findById(id).orElseThrow(this::missing);
    if (!"AVAILABLE".equals(f.getStatus()) || f.getSizeBytes() > 10 * 1024 * 1024)
      throw new BusinessRuleException("File is unavailable or too large.");
    try (var stream =
        s3.getObject(b -> b.bucket(bucket).key(f.getObjectKey()).ifMatch(f.getChecksum()))) {
      byte[] data = stream.readNBytes((int) f.getSizeBytes() + 1);
      if (data.length != f.getSizeBytes())
        throw new BusinessRuleException("Stored object size changed.");
      return data;
    } catch (java.io.IOException | S3Exception ex) {
      throw new BusinessRuleException("Stored object could not be read.");
    }
  }

  private boolean magic(String mime, byte[] b) {
    if (b.length < 12) return false;
    return switch (mime) {
      case "application/pdf" -> new String(b, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-");
      case "image/png" ->
          b[0] == (byte) 137
              && b[1] == 80
              && b[2] == 78
              && b[3] == 71
              && b[4] == 13
              && b[5] == 10
              && b[6] == 26
              && b[7] == 10;
      case "image/jpeg" -> b[0] == (byte) 255 && b[1] == (byte) 216 && b[2] == (byte) 255;
      case "image/webp" ->
          new String(b, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
              && new String(b, 8, 4, StandardCharsets.US_ASCII).equals("WEBP");
      default -> false;
    };
  }

  private FileView view(FileObject f) {
    return new FileView(
        f.getId(),
        f.getOriginalName(),
        f.getContentType(),
        f.getSizeBytes(),
        f.getStatus(),
        f.getVerifiedAt());
  }

  private ResourceNotFoundException missing() {
    return new ResourceNotFoundException("File was not found in this company.");
  }

  public record PdfContent(String filename, byte[] bytes) {}

  public record ImageContent(String contentType, byte[] bytes) {}

  public record FileRef(
      UUID id,
      UUID companyId,
      String objectKey,
      String originalName,
      String contentType,
      long sizeBytes,
      String checksum) {}
}
