package com.supplytrace.modules.transport.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "trip_stops")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TripStop {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "trip_id")
  private UUID tripId;

  @Column(name = "sequence_number")
  private int sequenceNumber;

  @Column(name = "workspace_id")
  private UUID workspaceId;

  @Column(name = "destination_location_id")
  private UUID destinationLocationId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "destination_snapshot")
  private String destinationSnapshot;

  @Column(name = "status")
  private String status;

  @Column(name = "arrived_at")
  private Instant arrivedAt;

  @Column(name = "completed_at")
  private Instant completedAt;

  public TripStop(UUID trip, int sequence, UUID workspace, UUID location) {
    id = UUID.randomUUID();
    tripId = trip;
    sequenceNumber = sequence;
    workspaceId = workspace;
    destinationLocationId = location;
    destinationSnapshot = "{}";
    status = "PENDING";
  }

  public void snapshot(String s) {
    destinationSnapshot = s;
  }

  public void reorder(int sequence) {
    sequenceNumber = sequence;
  }

  public void arrive(Instant now) {
    status = "ARRIVED";
    arrivedAt = now;
  }

  public void complete(Instant now) {
    status = "COMPLETED";
    completedAt = now;
  }

  public void cancel() {
    status = "CANCELLED";
  }
}
