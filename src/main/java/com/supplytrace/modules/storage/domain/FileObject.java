package com.supplytrace.modules.storage.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "files")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FileObject {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "owner_company_id")
  private UUID ownerCompanyId;

  @Column(name = "object_key")
  private String objectKey;

  @Column(name = "original_name")
  private String originalName;

  @Column(name = "content_type")
  private String contentType;

  @Column(name = "size_bytes")
  private long sizeBytes;

  @Column(name = "checksum")
  private String checksum;

  @Column(name = "status")
  private String status;

  @Column(name = "uploaded_by")
  private UUID uploadedBy;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "verified_at")
  private Instant verifiedAt;

  public FileObject(UUID company, String name, String mime, long size, UUID actor) {
    id = UUID.randomUUID();
    ownerCompanyId = company;
    originalName = name;
    contentType = mime;
    sizeBytes = size;
    uploadedBy = actor;
    createdAt = Instant.now();
    status = "PENDING";
    var date = LocalDate.now(ZoneOffset.UTC);
    String prefix = company != null ? "companies/" + company : "users/" + actor;
    objectKey =
        prefix
            + "/"
            + date.getYear()
            + "/"
            + String.format("%02d", date.getMonthValue())
            + "/"
            + id
            + "-"
            + name;
  }

  public void available(String key, String etag) {
    objectKey = key;
    checksum = etag;
    verifiedAt = Instant.now();
    status = "AVAILABLE";
  }
}
