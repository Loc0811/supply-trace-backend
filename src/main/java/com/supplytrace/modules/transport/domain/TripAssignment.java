package com.supplytrace.modules.transport.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "trip_assignments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TripAssignment {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "trip_id")
  private UUID tripId;

  @Column(name = "carrier_company_id")
  private UUID carrierCompanyId;

  @Column(name = "vehicle_id")
  private UUID vehicleId;

  @Column(name = "driver_membership_id")
  private UUID driverMembershipId;

  @Column(name = "assigned_by")
  private UUID assignedBy;

  @Column(name = "assigned_at")
  private Instant assignedAt;

  @Column(name = "ended_at")
  private Instant endedAt;

  public TripAssignment(
      UUID trip, UUID carrier, UUID vehicle, UUID driver, UUID actor, Instant now) {
    id = UUID.randomUUID();
    tripId = trip;
    carrierCompanyId = carrier;
    vehicleId = vehicle;
    driverMembershipId = driver;
    assignedBy = actor;
    assignedAt = now;
  }

  public void end(Instant now) {
    endedAt = now;
  }
}
