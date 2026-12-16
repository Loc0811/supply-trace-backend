package com.supplytrace.modules.company.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "companies")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Company {
  @Id private UUID id;
  private String name;
  private String taxCode;
  private UUID ownerUserId;

  @Enumerated(EnumType.STRING)
  private CompanyStatus status;

  private Instant createdAt;
  private Instant updatedAt;
  @Version private Long version;

  public Company(String name, String taxCode, UUID owner) {
    id = UUID.randomUUID();
    this.name = name;
    this.taxCode = taxCode;
    ownerUserId = owner;
    status = CompanyStatus.ACTIVE;
    createdAt = Instant.now();
    updatedAt = createdAt;
  }

  public void update(String name, String taxCode) {
    if (name != null) this.name = name;
    if (taxCode != null) this.taxCode = taxCode;
    updatedAt = Instant.now();
  }
}
