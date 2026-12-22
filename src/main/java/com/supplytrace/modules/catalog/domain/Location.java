package com.supplytrace.modules.catalog.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "locations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Location {
  @Id private UUID id;
  private UUID companyId;
  private UUID workspaceId;
  private String name;
  private String address;
  private BigDecimal latitude;
  private BigDecimal longitude;

  @Enumerated(EnumType.STRING)
  private CatalogStatus status;

  public Location(
      UUID company, UUID workspace, String name, String address, BigDecimal lat, BigDecimal lon) {
    id = UUID.randomUUID();
    companyId = company;
    workspaceId = workspace;
    this.name = name;
    this.address = address;
    latitude = lat;
    longitude = lon;
    status = CatalogStatus.ACTIVE;
  }

  public void update(
      UUID workspace,
      String name,
      String address,
      BigDecimal lat,
      BigDecimal lon,
      CatalogStatus status,
      boolean clearCoordinates) {
    if (workspace != null) workspaceId = workspace;
    if (name != null) this.name = name;
    if (address != null) this.address = address;
    if (lat != null || lon != null || clearCoordinates) {
      latitude = lat;
      longitude = lon;
    }
    if (status != null) this.status = status;
  }
}
