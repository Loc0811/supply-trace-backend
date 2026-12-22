package com.supplytrace.modules.access.application;

import com.supplytrace.modules.access.infrastructure.AccessQueryRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service("tripAccess")
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class TripAccessEvaluator {
  private final AuthorizationService authz;
  private final AccessQueryRepository queries;

  public boolean canManageTrip(UUID trip) {
    var c = authz.company();
    return authz.canCompany(c.companyId(), "COMPANY:supply_trip.manage")
            && queries.tripOrganizer(trip, c.companyId(), true)
        || authz.canCompany(c.companyId(), "COMPANY:pickup_trip.manage")
            && queries.tripOrganizer(trip, c.companyId(), false);
  }

  public boolean canDispatchTrip(UUID trip) {
    var c = authz.company();
    return authz.canCompany(c.companyId(), "COMPANY:transport.dispatch")
        && queries.tripCarrier(trip, c.companyId());
  }

  public boolean canStartTrip(UUID trip) {
    return driver(trip, "CARRIER_ASSIGNED");
  }

  public boolean canDriveTrip(UUID trip) {
    return driver(trip, "IN_TRANSIT");
  }

  private boolean driver(UUID trip, String state) {
    var c = authz.company();
    return authz.canCompany(c.companyId(), "COMPANY:transport.drive")
        && queries.tripDriverAt(trip, c.companyId(), c.membershipId(), state);
  }

  public boolean canReadSelection(UUID trip) {
    var c = authz.company();
    return canBidTransport()
        || queries.tripCompany(trip, c.companyId(), "ORGANIZER")
            && (authz.canCompany(c.companyId(), "COMPANY:supply_trip.manage")
                || authz.canCompany(c.companyId(), "COMPANY:pickup_trip.manage"));
  }

  public boolean canBidTransport() {
    var c = authz.company();
    return authz.canCompany(c.companyId(), "COMPANY:transport.bid");
  }

  public boolean canViewTripAsParticipant(UUID trip) {
    var c = authz.company();
    return queries.tripCompany(trip, c.companyId(), "ORGANIZER")
            && (authz.canCompany(c.companyId(), "COMPANY:supply_trip.manage")
                || authz.canCompany(c.companyId(), "COMPANY:pickup_trip.manage"))
        || queries.tripCompany(trip, c.companyId(), "CARRIER")
            && (authz.canCompany(c.companyId(), "COMPANY:transport.dispatch")
                || authz.canCompany(c.companyId(), "COMPANY:transport.bid"))
        || authz.canCompany(c.companyId(), "COMPANY:transport.drive")
            && queries.tripDriverView(trip, c.membershipId());
  }

  public boolean canViewTripForWorkspace(UUID trip, UUID workspace) {
    return (authz.canWorkspace(workspace, "WORKSPACE:delivery.view")
            || authz.canWorkspace(workspace, "WORKSPACE:receipt.confirm"))
        && queries.workspaceTrip(trip, workspace);
  }

  public boolean canViewPositionForWorkspace(UUID trip, UUID workspace) {
    return canViewTripForWorkspace(trip, workspace)
        && queries.workspaceTripPending(trip, workspace);
  }
}
