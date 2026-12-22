package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.transport.api.VehicleDtos.*;
import com.supplytrace.modules.transport.domain.Vehicle;
import com.supplytrace.modules.transport.infrastructure.VehicleRepository;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.PageResponse;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VehicleService {
  private final VehicleRepository vehicles;
  private final CompanyService companies;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;

  @Transactional(readOnly = true)
  public PageResponse<View> list(UUID c, Pageable p) {
    return PageResponse.from(vehicles.findByCompanyId(c, p).map(this::view));
  }

  @Transactional
  public View create(UUID c, Create in) {
    companies.lockActiveCompany(c);
    var v = vehicles.saveAndFlush(new Vehicle(c, plate(in.plateNumber()), in.capacityKg()));
    record(c, v.getId());
    return view(v);
  }

  @Transactional
  public View update(UUID c, UUID id, Update in) {
    companies.lockActiveCompany(c);
    var v =
        vehicles
            .lock(id)
            .filter(x -> x.getCompanyId().equals(c))
            .orElseThrow(
                () -> new ResourceNotFoundException("Vehicle was not found in this company."));
    boolean busy = vehicles.inTransit(id);
    if (busy
        && (in.status() != null && !in.status().equals("ACTIVE")
            || in.capacityKg() != null
            || in.plateNumber() != null))
      throw new ConflictException(
          "A vehicle in transit cannot change availability, plate or capacity.");
    v.update(
        in.plateNumber() == null ? null : plate(in.plateNumber()), in.capacityKg(), in.status());
    record(c, id);
    return view(v);
  }

  private String plate(String s) {
    String p = s.trim().toUpperCase(Locale.ROOT).replaceAll("[\\s.-]", "");
    if (!p.matches("[A-Z0-9]{3,30}"))
      throw new BusinessRuleException("Invalid normalized plate number.");
    return p;
  }

  private View view(Vehicle v) {
    return new View(
        v.getId(), v.getCompanyId(), v.getPlateNumber(), v.getCapacityKg(), v.getStatus());
  }

  private void record(UUID c, UUID id) {
    audit.record(actors.current().userId(), c, null, "VEHICLE_UPDATED", "VEHICLE", id, Map.of());
  }
}
