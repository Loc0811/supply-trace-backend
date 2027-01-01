package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.access.application.*;
import com.supplytrace.modules.transport.api.TripPlanningDtos.*;
import com.supplytrace.modules.transport.infrastructure.*;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.PageResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, timeout = 5)
public class TripPlanningService {
  private final AuthorizationService authz;
  private final TripAccessEvaluator access;
  private final TripRepository trips;
  private final TripPlanningRepository planning;

  public PageResponse<PickupOption> pickups(Pageable page) {
    UUID company = authz.company().companyId();
    boolean supply = authz.canCompany(company, "COMPANY:supply_trip.manage"),
        pickup = authz.canCompany(company, "COMPANY:pickup_trip.manage");
    authz.require(supply || pickup);
    return planning.pickups(company, supply, pickup, page);
  }

  public PageResponse<DeliveryOption> deliveries(UUID id, Pageable page) {
    authz.require(access.canManageTrip(id));
    var trip =
        trips.findById(id).orElseThrow(() -> new ResourceNotFoundException("Trip was not found."));
    if (!trip.getStatus().equals("DRAFT"))
      throw new ConflictException("Trip planning requires DRAFT.");
    UUID company = authz.company().companyId();
    return planning.deliveries(
        id,
        company,
        trip.getPickupSupplierCompanyId(),
        authz.canCompany(company, "COMPANY:supply_trip.manage"),
        authz.canCompany(company, "COMPANY:pickup_trip.manage"),
        page);
  }
}
