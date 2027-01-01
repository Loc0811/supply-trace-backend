package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.access.application.*;
import com.supplytrace.modules.transport.api.TripDtos.*;
import com.supplytrace.modules.transport.infrastructure.TripReadRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.SearchFilters;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, timeout = 5)
@RequiredArgsConstructor
public class TripQueryService {
  private final TripReadRepository reads;
  private final AuthorizationService authz;
  private final TripAccessEvaluator access;

  public PageResponse<Summary> list(SearchFilters.Trip filter, Pageable page) {
    var c = authz.company();
    boolean organizer =
        authz.canCompany(c.companyId(), "COMPANY:supply_trip.manage")
            || authz.canCompany(c.companyId(), "COMPANY:pickup_trip.manage");
    boolean carrier =
        authz.canCompany(c.companyId(), "COMPANY:transport.dispatch")
            || authz.canCompany(c.companyId(), "COMPANY:transport.bid");
    boolean driver = authz.canCompany(c.companyId(), "COMPANY:transport.drive");
    return reads.participants(
        c.companyId(), c.membershipId(), organizer, carrier, driver, filter, page);
  }

  public PageResponse<Summary> workspace(UUID workspace, SearchFilters.Trip filter, Pageable page) {
    authz.require(
        authz.canWorkspace(workspace, "WORKSPACE:delivery.view")
            || authz.canWorkspace(workspace, "WORKSPACE:receipt.confirm"));
    return reads.workspace(workspace, filter, page);
  }

  public PageResponse<EventView> events(UUID trip, UUID workspace, Pageable page) {
    authz.require(
        workspace == null
            ? access.canViewTripAsParticipant(trip)
            : access.canViewTripForWorkspace(trip, workspace));
    return reads.events(trip, workspace, page);
  }
}
