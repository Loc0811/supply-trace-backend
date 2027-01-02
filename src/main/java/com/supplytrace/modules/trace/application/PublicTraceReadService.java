package com.supplytrace.modules.trace.application;

import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.modules.trace.api.TraceDtos.*;
import com.supplytrace.modules.trace.infrastructure.*;
import com.supplytrace.shared.exception.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class PublicTraceReadService {
  private final TraceQueries queries;
  private final TracePublicCache cache;
  private final ObjectMapper json;
  private final StorageService storage;
  private final Semaphore permits = new Semaphore(16);
  private final Object[] stripes = new Object[64];

  {
    Arrays.setAll(stripes, i -> new Object());
  }

  public PublicView read(String token) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{32,100}")) throw missing();
    var hit = decode(cache.get(token));
    if (hit != null) return hit;
    boolean acquired = false;
    try {
      acquired = permits.tryAcquire(200, TimeUnit.MILLISECONDS);
      if (!acquired)
        throw new DomainException(
            HttpStatus.SERVICE_UNAVAILABLE, "Trace service is busy; retry shortly.");
      synchronized (stripes[(token.hashCode() & Integer.MAX_VALUE) % stripes.length]) {
        hit = decode(cache.get(token));
        if (hit != null) return hit;
        var gate = queries.gate(token).orElseThrow(this::missing);
        String stamp = cache.stamp(token);
        var live = queries.live(gate.id());
        History history = json.readValue(live.history(), History.class);
        var ids = new HashSet<UUID>();
        history.certificates().forEach(c -> ids.add(c.certificateId()));
        history.companyCertificates().forEach(c -> ids.add(c.certificateId()));
        var revoked = queries.revoked(ids);
        var actual =
            new History(
                history.schemaVersion(),
                history.batchCode(),
                history.supplierCompanyId(),
                history.carrierCompanyId(),
                history.distributorCompanyId(),
                history.workspaceId(),
                history.supplierProductId(),
                history.workspaceProductId(),
                history.product(),
                history.productionCycle(),
                history.journals(),
                certificates(history.certificates(), revoked),
                certificates(history.companyCertificates(), revoked),
                history.transportation(),
                history.receipt());
        var result =
            new PublicView(token, gate.revision(), gate.publishedAt(), live.names(), actual);
        // Recheck status/revision after assembling: never refill a cache from an older publication.
        var current = queries.gate(token).orElseThrow(this::missing);
        if (current.revision() != gate.revision())
          throw new DomainException(HttpStatus.CONFLICT, "Trace changed; retry the request.");
        cache.put(token, stamp, json.writeValueAsString(result));
        return result;
      }
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, "Trace service is busy.");
    } finally {
      if (acquired) permits.release();
    }
  }

  public StorageService.PdfContent certificatePdf(String token, UUID certificateId) {
    var view = read(token);
    var batchCertificate =
        view.history().certificates().stream()
            .filter(c -> c.certificateId().equals(certificateId))
            .findFirst();
    var match =
        batchCertificate
            .or(
                () ->
                    view.history().companyCertificates().stream()
                        .filter(c -> c.certificateId().equals(certificateId))
                        .findFirst())
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Certificate was not found in this public trace."));
    // read() has released its permit before the PDF download acquires another one.
    boolean acquired = false;
    try {
      acquired = permits.tryAcquire(200, TimeUnit.MILLISECONDS);
      if (!acquired)
        throw new DomainException(
            HttpStatus.SERVICE_UNAVAILABLE, "Trace service is busy; retry shortly.");
      var gate = queries.gate(token).orElseThrow(this::missing);
      var fileId =
          batchCertificate.isPresent()
              ? queries
                  .batchCertificateFileId(gate.batchId(), certificateId, match.companyId())
                  .or(() -> queries.approvedCertificateFileId(certificateId, match.companyId()))
              : queries.approvedCertificateFileId(certificateId, match.companyId());
      return storage.readVerifiedPdf(
          fileId.orElseThrow(
              () ->
                  new ResourceNotFoundException(
                      "Certificate PDF was not found in this public trace.")),
          match.companyId());
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, "Trace service is busy.");
    } finally {
      if (acquired) permits.release();
    }
  }

  public StorageService.ImageContent productImage(String token) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{32,100}")) throw missing();
    boolean acquired = false;
    try {
      acquired = permits.tryAcquire(200, TimeUnit.MILLISECONDS);
      if (!acquired)
        throw new DomainException(
            HttpStatus.SERVICE_UNAVAILABLE, "Trace service is busy; retry shortly.");
      var gate = queries.gate(token).orElseThrow(this::missing);
      UUID fileId =
          queries
              .productImageFileId(gate.batchId())
              .orElseThrow(
                  () ->
                      new ResourceNotFoundException(
                          "Product image was not found in this public trace."));
      return storage.readVerifiedImage(fileId);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, "Trace service is busy.");
    } finally {
      if (acquired) permits.release();
    }
  }

  public void requirePublished(String token) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{32,100}")) throw missing();
    if (cache.contains(token)) return;
    boolean acquired = false;
    try {
      acquired = permits.tryAcquire(200, TimeUnit.MILLISECONDS);
      if (!acquired)
        throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, "Trace service is busy.");
      queries.gate(token).orElseThrow(this::missing);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, "Trace service is busy.");
    } finally {
      if (acquired) permits.release();
    }
  }

  private PublicView decode(String value) {
    if (value == null) return null;
    try {
      var r = json.readValue(value, PublicView.class);
      return r;
    } catch (RuntimeException ex) {
      return null;
    }
  }

  private List<Certificate> certificates(List<Certificate> source, Set<UUID> revoked) {
    return source.stream()
        .map(
            c ->
                new Certificate(
                    c.certificateId(),
                    c.companyId(),
                    c.scope(),
                    c.name(),
                    c.number(),
                    c.issuer(),
                    c.scopeDescription(),
                    c.validFrom(),
                    c.validUntil(),
                    c.revokedAtPublication(),
                    c.revokedAtPublication() || revoked.contains(c.certificateId())))
        .toList();
  }

  private ResourceNotFoundException missing() {
    return new ResourceNotFoundException("Public trace was not found.");
  }
}
