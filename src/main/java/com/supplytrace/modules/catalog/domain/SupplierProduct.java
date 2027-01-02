package com.supplytrace.modules.catalog.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "supplier_products")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplierProduct {
  @Id private UUID id;
  private UUID companyId;
  private String code;
  private String name;
  private String description;

  @Column(name = "image_file_id")
  private UUID imageFileId;

  @Enumerated(EnumType.STRING)
  private CatalogStatus status;

  private Instant createdAt;
  private Instant updatedAt;
  @Version private Long version;

  public SupplierProduct(UUID company, String code, String name, String description) {
    this(company, code, name, description, null);
  }

  public SupplierProduct(
      UUID company, String code, String name, String description, UUID imageFileId) {
    id = UUID.randomUUID();
    companyId = company;
    this.code = code;
    this.name = name;
    this.description = description;
    this.imageFileId = imageFileId;
    status = CatalogStatus.ACTIVE;
    createdAt = Instant.now();
    updatedAt = createdAt;
  }

  public void update(
      String code,
      String name,
      String description,
      CatalogStatus status,
      boolean updateImage,
      UUID imageFileId) {
    if (code != null) this.code = code;
    if (name != null) this.name = name;
    if (description != null) this.description = description;
    if (status != null) this.status = status;
    if (updateImage) this.imageFileId = imageFileId;
    updatedAt = Instant.now();
  }
}
