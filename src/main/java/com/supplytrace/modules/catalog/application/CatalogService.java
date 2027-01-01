package com.supplytrace.modules.catalog.application;

import com.supplytrace.modules.catalog.api.CatalogDtos.*;
import com.supplytrace.modules.catalog.domain.*;
import com.supplytrace.modules.catalog.infrastructure.*;
import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.workspace.application.WorkspaceService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import com.supplytrace.shared.web.SearchFilters;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CatalogService {
  private final SearchQueryRepository searches;
  private final UnitRepository units;
  private final LocationRepository locations;
  private final CatalogUsageRepository usage;
  private final CompanyService companies;
  private final WorkspaceService workspaces;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<UnitView> units(Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.asc("code"), Sort.Order.asc("id")));
    return PageResponse.from(units.findByActiveTrue(page).map(UnitView::from));
  }

  @Transactional
  public UnitView createUnit(UnitCreate input) {
    requireText(input.code());
    requireText(input.name());
    var u = units.saveAndFlush(new Unit(input.code(), input.name(), input.allowsFraction()));
    record(null, "UNIT_CREATED", "UNIT", u.getId());
    return UnitView.from(u);
  }

  @Transactional
  public UnitView updateUnit(UUID id, UnitUpdate input) {
    var u = units.lock(id).orElseThrow(() -> missing("Unit"));
    if (usage.unitUsed(id)
        && ((input.code() != null && !input.code().equals(u.getCode()))
            || (input.allowsFraction() != null && input.allowsFraction() != u.isAllowsFraction())))
      throw new BusinessRuleException("Code and fractional behavior of a used unit cannot change.");
    if (input.code() != null) requireText(input.code());
    if (input.name() != null) requireText(input.name());
    u.update(input.code(), input.name(), input.allowsFraction(), input.active());
    record(null, "UNIT_UPDATED", "UNIT", id);
    return UnitView.from(u);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<LocationView> locations(
      UUID company, SearchFilters.Basic filter, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));
    var spec =
        new SearchQuery(" from locations x", "x", "x.name asc,x.id asc")
            .and("x.company_id=:scope", "scope", company)
            .search(filter.q(), null, "x.name", "x.address")
            .equal("x.status", filter.status(), "ACTIVE", "INACTIVE");
    return PageResponse.from(searches.page(Location.class, spec, page).map(LocationView::from));
  }

  @Transactional
  public LocationView createLocation(UUID company, LocationCreate input) {
    companies.lockActiveCompany(company);
    coordinates(input.latitude(), input.longitude());
    if (input.workspaceId() != null) workspaces.requireOwnedWorkspace(input.workspaceId(), company);
    var l =
        locations.saveAndFlush(
            new Location(
                company,
                input.workspaceId(),
                input.name().trim(),
                input.address().trim(),
                input.latitude(),
                input.longitude()));
    record(company, "LOCATION_CREATED", "LOCATION", l.getId());
    return LocationView.from(l);
  }

  @Transactional
  public LocationView updateLocation(UUID company, UUID id, LocationUpdate input) {
    companies.lockActiveCompany(company);
    var l = locations.findByIdAndCompanyId(id, company).orElseThrow(() -> missing("Location"));
    if (input.workspaceId() != null) workspaces.requireOwnedWorkspace(input.workspaceId(), company);
    coordinates(input.latitude(), input.longitude());
    if (Boolean.TRUE.equals(input.clearCoordinates())
        && (input.latitude() != null || input.longitude() != null))
      throw new BusinessRuleException("Do not provide coordinates when clearing them.");
    if (input.name() != null) requireText(input.name());
    if (input.address() != null) requireText(input.address());
    l.update(
        input.workspaceId(),
        input.name(),
        input.address(),
        input.latitude(),
        input.longitude(),
        input.status(),
        Boolean.TRUE.equals(input.clearCoordinates()));
    record(company, "LOCATION_UPDATED", "LOCATION", id);
    return LocationView.from(l);
  }

  @Transactional(readOnly = true)
  public void validateQuantityForUnit(UUID id, BigDecimal quantity) {
    var u = requireUnit(id);
    if (quantity == null || quantity.signum() < 0)
      throw new BusinessRuleException("Quantity must be non-negative.");
    if (!u.isAllowsFraction() && quantity.stripTrailingZeros().scale() > 0)
      throw new BusinessRuleException("This unit requires an integer quantity.");
  }

  @Transactional(readOnly = true)
  public void validateRecordedQuantityForUnit(UUID id, BigDecimal quantity) {
    var u = units.findById(id).orElseThrow(() -> missing("Unit"));
    if (quantity == null || quantity.signum() < 0)
      throw new BusinessRuleException("Quantity must be non-negative.");
    if (!u.isAllowsFraction() && quantity.stripTrailingZeros().scale() > 0)
      throw new BusinessRuleException("This unit requires an integer quantity.");
  }

  @Transactional(readOnly = true)
  public Unit requireUnit(UUID id) {
    var u = units.findById(id).orElseThrow(() -> missing("Unit"));
    if (!u.isActive()) throw new BusinessRuleException("Unit is inactive.");
    return u;
  }

  @Transactional(readOnly = true)
  public Location requireLocation(UUID id, UUID company) {
    var l = locations.findByIdAndCompanyId(id, company).orElseThrow(() -> missing("Location"));
    if (l.getStatus() != CatalogStatus.ACTIVE)
      throw new BusinessRuleException("Location is inactive.");
    return l;
  }

  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
  public Unit lockUnitForUse(UUID id) {
    var u = units.lockForUse(id).orElseThrow(() -> missing("Unit"));
    if (!u.isActive()) throw new BusinessRuleException("Unit is inactive.");
    return u;
  }

  private void coordinates(BigDecimal lat, BigDecimal lon) {
    if ((lat == null) != (lon == null)
        || lat != null
            && (lat.abs().compareTo(BigDecimal.valueOf(90)) > 0
                || lon.abs().compareTo(BigDecimal.valueOf(180)) > 0))
      throw new BusinessRuleException("Coordinates must be a valid latitude/longitude pair.");
  }

  private void requireText(String value) {
    if (value.isBlank()) throw new BusinessRuleException("Text must not be blank.");
  }

  private ResourceNotFoundException missing(String type) {
    return new ResourceNotFoundException(type + " was not found in this scope.");
  }

  private void record(UUID company, String action, String type, UUID id) {
    audit.record(actors.current().userId(), company, null, action, type, id, Map.of());
  }
}
