package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.modules.transport.api.VehicleDtos.*;
import com.supplytrace.modules.transport.domain.Vehicle;
import com.supplytrace.modules.transport.infrastructure.VehicleRepository;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import com.supplytrace.shared.web.SearchFilters;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VehicleService {
  private final SearchQueryRepository searches;
  private final VehicleRepository vehicles;
  private final CompanyService companies;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final StorageService storage;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<View> list(UUID c, SearchFilters.Basic filter, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.asc("plateNumber"), Sort.Order.asc("id")));
    var spec =
        new SearchQuery(" from vehicles x", "x", "x.plate_number asc,x.id asc")
            .and("x.company_id=:scope", "scope", c)
            .search(filter.q(), null, "x.plate_number")
            .equal("x.status", filter.status(), "ACTIVE", "MAINTENANCE", "INACTIVE");
    var found = searches.page(Vehicle.class, spec, page);
    var urls =
        storage.presignInlineImages(
            found.getContent().stream().map(Vehicle::getImageFileId).toList(),
            Duration.ofMinutes(15));
    return PageResponse.from(
        found.map(
            v -> view(v, v.getImageFileId() == null ? null : urls.get(v.getImageFileId()))));
  }

  @Transactional
  public View create(UUID c, Create in) {
    companies.lockActiveCompany(c);
    if (in.imageFileId() != null) storage.requireAvailableFile(in.imageFileId(), c, "image/");
    var v =
        vehicles.saveAndFlush(
            new Vehicle(c, plate(in.plateNumber()), in.capacityKg(), in.imageFileId()));
    record(c, v.getId());
    return view(v, storage.presignInlineImage(v.getImageFileId(), Duration.ofMinutes(15)));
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
    boolean clearImage = Boolean.TRUE.equals(in.clearImage());
    boolean updateImage = clearImage || in.imageFileId() != null;
    UUID nextImage = null;
    if (!clearImage && in.imageFileId() != null) {
      if (!in.imageFileId().equals(v.getImageFileId()))
        storage.requireAvailableFile(in.imageFileId(), c, "image/");
      nextImage = in.imageFileId();
    }
    v.update(
        in.plateNumber() == null ? null : plate(in.plateNumber()),
        in.capacityKg(),
        in.status(),
        updateImage,
        nextImage);
    record(c, id);
    return view(v, storage.presignInlineImage(v.getImageFileId(), Duration.ofMinutes(15)));
  }

  private String plate(String s) {
    String p = s.trim().toUpperCase(Locale.ROOT).replaceAll("[\\s.-]", "");
    if (!p.matches("[A-Z0-9]{3,30}"))
      throw new BusinessRuleException("Invalid normalized plate number.");
    return p;
  }

  private View view(Vehicle v, String imageUrl) {
    return new View(
        v.getId(),
        v.getCompanyId(),
        v.getPlateNumber(),
        v.getCapacityKg(),
        v.getStatus(),
        v.getImageFileId(),
        imageUrl);
  }

  private void record(UUID c, UUID id) {
    audit.record(actors.current().userId(), c, null, "VEHICLE_UPDATED", "VEHICLE", id, Map.of());
  }
}
