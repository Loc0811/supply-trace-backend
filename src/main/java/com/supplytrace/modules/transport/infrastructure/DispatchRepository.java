package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.shared.exception.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class DispatchRepository {
  private final JdbcTemplate jdbc;

  public UUID lockDriver(UUID membership, UUID carrier) {
    var r =
        jdbc.queryForList(
            "select m.user_id from company_memberships m join users u on u.id=m.user_id and"
                + " u.status='ACTIVE' where m.id=? and m.company_id=? and m.status='ACTIVE' and"
                + " m.left_at is null for update of m",
            membership,
            carrier);
    if (r.isEmpty())
      throw new BusinessRuleException("Driver must be an active member of the carrier company.");
    return (UUID) r.getFirst().get("user_id");
  }

  public boolean busy(UUID trip, UUID vehicle, UUID driver) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from trip_assignments a join trips t on t.id=a.trip_id where"
                + " a.trip_id<>? and a.ended_at is null and t.status='IN_TRANSIT' and"
                + " (a.vehicle_id=? or a.driver_membership_id=?))",
            Boolean.class,
            trip,
            vehicle,
            driver));
  }

  public Map<String, Object> current(UUID trip) {
    var r =
        jdbc.queryForList(
            "select id,driver_membership_id,carrier_company_id from trip_assignments where"
                + " trip_id=? and ended_at is null",
            trip);
    if (r.isEmpty()) throw new BusinessRuleException("Trip has no active assignment.");
    return r.getFirst();
  }
}
