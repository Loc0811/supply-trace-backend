package com.supplytrace.modules.access.application;

import com.supplytrace.modules.access.infrastructure.AccessQueryRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class TripAccessEvaluator {
  private final AuthorizationService authz;
  private final AccessQueryRepository queries;

  public boolean canManageTrip(UUID trip) {
    var c = authz.company();
    return (authz.canCompany(c.companyId(), "COMPANY:supply_trip.manage")
            && queries.tripOrganizer(trip, c.companyId(), true))
        || (authz.canCompany(c.companyId(), "COMPANY:pickup_trip.manage")
            && queries.tripOrganizer(trip, c.companyId(), false));
  }

  public boolean canDispatchTrip(UUID trip) {
    var c = authz.company();
    return authz.canCompany(c.companyId(), "COMPANY:transport.dispatch")
        && queries.tripCarrier(trip, c.companyId());
  }

  public boolean canDriveTrip(UUID trip) {
    var c = authz.company();
    return authz.canCompany(c.companyId(), "COMPANY:transport.drive")
        && queries.tripDriver(trip, c.companyId(), c.membershipId());
  }

  public boolean canViewTripForWorkspace(UUID trip, UUID workspace) {
    return authz.canWorkspace(workspace, "WORKSPACE:delivery.view")
        && queries.workspaceTrip(trip, workspace);
  }
}
