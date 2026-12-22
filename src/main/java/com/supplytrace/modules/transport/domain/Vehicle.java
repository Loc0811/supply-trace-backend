package com.supplytrace.modules.transport.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "vehicles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vehicle {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "company_id")
  private UUID companyId;

  @Column(name = "plate_number")
  private String plateNumber;

  @Column(name = "capacity_kg")
  private java.math.BigDecimal capacityKg;

  @Column(name = "status")
  private String status;

  public Vehicle(UUID company, String plate, java.math.BigDecimal capacity) {
    id = UUID.randomUUID();
    companyId = company;
    plateNumber = plate;
    capacityKg = capacity;
    status = "ACTIVE";
  }

  public void update(String plate, java.math.BigDecimal capacity, String state) {
    if (plate != null) plateNumber = plate;
    if (capacity != null) capacityKg = capacity;
    if (state != null) status = state;
  }
}
