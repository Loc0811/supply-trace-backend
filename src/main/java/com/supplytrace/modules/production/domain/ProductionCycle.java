package com.supplytrace.modules.production.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "production_cycles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductionCycle {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "company_id")
  private UUID companyId;

  @Column(name = "supplier_product_id")
  private UUID supplierProductId;

  @Column(name = "name")
  private String name;

  @Column(name = "production_type")
  private String productionType;

  @Column(name = "location_id")
  private UUID locationId;

  @Column(name = "started_on")
  private LocalDate startedOn;

  @Column(name = "expected_end_on")
  private LocalDate expectedEndOn;

  @Column(name = "ended_on")
  private LocalDate endedOn;

  @Column(name = "status")
  private String status;

  @Column(name = "created_by")
  private UUID createdBy;

  @Version
  @Column(name = "version")
  private Long version;

  public ProductionCycle(
      UUID company,
      UUID product,
      String name,
      String type,
      UUID location,
      LocalDate start,
      LocalDate expected,
      UUID actor) {
    id = UUID.randomUUID();
    companyId = company;
    supplierProductId = product;
    this.name = name;
    productionType = type;
    locationId = location;
    startedOn = start;
    expectedEndOn = expected;
    createdBy = actor;
    status = "ACTIVE";
  }

  public void update(
      String name, UUID location, LocalDate expected, LocalDate ended, String state) {
    if (name != null) this.name = name;
    if (location != null) locationId = location;
    if (expected != null) expectedEndOn = expected;
    if (ended != null) endedOn = ended;
    if (state != null) status = state;
  }
}
