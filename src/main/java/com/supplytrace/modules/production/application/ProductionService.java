package com.supplytrace.modules.production.application;

import com.supplytrace.modules.catalog.application.CatalogQueryService;
import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.production.api.ProductionDtos.*;
import com.supplytrace.modules.production.domain.*;
import com.supplytrace.modules.production.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import com.supplytrace.shared.web.SearchFilters;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductionService {
  private final SearchQueryRepository searches;
  private final ProductionCycleRepository cycles;
  private final ProductionUsageRepository usage;
  private final ActivityTypeRepository types;
  private final ActivityTypeVersionRepository versions;
  private final CatalogQueryService catalog;
  private final CompanyService companies;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final tools.jackson.databind.ObjectMapper json;
  private final FieldSchemaValidator validator;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<CycleView> cycles(UUID c, SearchFilters.Cycle filter, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("startedOn"), Sort.Order.desc("id")));
    var spec =
        new SearchQuery(
                " from production_cycles x join supplier_products sp on"
                    + " sp.id=x.supplier_product_id",
                "x",
                "x.started_on desc,x.id desc")
            .and("x.company_id=:company", "company", c)
            .search(filter.q(), null, "x.name", "sp.code", "sp.name")
            .equal("x.status", filter.status(), "ACTIVE", "COMPLETED", "CANCELLED");
    if (filter.supplierProductId() != null)
      spec.and("x.supplier_product_id=:product", "product", filter.supplierProductId());
    return PageResponse.from(searches.page(ProductionCycle.class, spec, page).map(this::view));
  }

  @Transactional(readOnly = true, timeout = 5)
  public CycleView cycle(UUID companyId, UUID cycleId) {
    return view(requireCycle(companyId, cycleId));
  }

  @Transactional
  public CycleView create(UUID c, CycleCreate in) {
    companies.lockActiveCompany(c);
    catalog.requireSupplierProduct(in.supplierProductId(), c);
    if (in.locationId() != null) catalog.requireLocation(in.locationId(), c);
    dates(in.startedOn(), in.expectedEndOn(), null);
    var cycle =
        cycles.saveAndFlush(
            new ProductionCycle(
                c,
                in.supplierProductId(),
                in.name().trim(),
                in.productionType(),
                in.locationId(),
                in.startedOn(),
                in.expectedEndOn(),
                actors.current().userId()));
    record(c, "PRODUCTION_CYCLE_CREATED", cycle.getId());
    return view(cycle);
  }

  @Transactional
  public CycleView update(UUID c, UUID id, CycleUpdate in) {
    companies.lockActiveCompany(c);
    var e = requireCycle(c, id);
    if (!e.getStatus().equals("ACTIVE"))
      throw new ConflictException("Closed cycle cannot be changed.");
    if ("CANCELLED".equals(in.status()) && usage.hasLinkedBatches(id))
      throw new ConflictException(
          "A cycle referenced by a non-cancelled batch cannot be cancelled.");
    if (in.version() != null && !in.version().equals(e.getVersion()))
      throw new ConflictException("Cycle version changed; reload before updating.");
    if (in.locationId() != null) catalog.requireLocation(in.locationId(), c);
    if (in.name() != null && in.name().isBlank())
      throw new BusinessRuleException("Name must not be blank.");
    dates(
        e.getStartedOn(),
        in.expectedEndOn() == null ? e.getExpectedEndOn() : in.expectedEndOn(),
        in.endedOn());
    e.update(
        in.name() == null ? null : in.name().trim(),
        in.locationId(),
        in.expectedEndOn(),
        in.endedOn(),
        in.status());
    cycles.flush();
    record(c, "PRODUCTION_CYCLE_UPDATED", id);
    return view(e);
  }

  @Transactional(readOnly = true)
  public ProductionCycle requireCycle(UUID c, UUID id) {
    return cycles.findByIdAndCompanyId(id, c).orElseThrow(() -> missing("Cycle"));
  }

  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
  public void lockActiveCycleForJournal(UUID company, UUID id) {
    // Company lock is shared with cycle closure; take it before Cycle -> Journal locks.
    companies.lockActiveCompany(company);
    var cycle =
        cycles
            .lock(id)
            .filter(c -> c.getCompanyId().equals(company))
            .orElseThrow(() -> missing("Cycle"));
    if (!"ACTIVE".equals(cycle.getStatus()))
      throw new ConflictException(
          "Journals are read-only after their cycle is completed or cancelled.");
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<TypeView> types(UUID c, Pageable p) {
    p = Pageables.sanitize(p, Sort.by(Sort.Order.asc("name"), Sort.Order.desc("id")));
    return PageResponse.from(types.findByCompanyId(c, p).map(this::view));
  }

  @Transactional
  public TypeView createType(UUID c, TypeCreate in) {
    companies.lockActiveCompany(c);
    var e =
        types.saveAndFlush(
            new ActivityType(c, in.code().trim().toUpperCase(Locale.ROOT), in.name().trim()));
    record(c, "ACTIVITY_TYPE_CREATED", e.getId());
    return view(e);
  }

  @Transactional
  public TypeView updateType(UUID c, UUID id, TypeUpdate in) {
    var e =
        types
            .lock(id)
            .filter(t -> t.getCompanyId().equals(c))
            .orElseThrow(() -> missing("Activity type"));
    if (in.name() != null && in.name().isBlank())
      throw new BusinessRuleException("Name must not be blank.");
    e.update(in.name() == null ? null : in.name().trim(), in.status());
    record(c, "ACTIVITY_TYPE_UPDATED", id);
    return view(e);
  }

  @Transactional
  public VersionView createVersion(UUID c, UUID id, VersionCreate in) {
    var e =
        types
            .lock(id)
            .filter(t -> t.getCompanyId().equals(c))
            .orElseThrow(() -> missing("Activity type"));
    if (!e.getStatus().equals("ACTIVE"))
      throw new BusinessRuleException("Activity type is inactive.");
    validator.validateDefinition(in.fieldSchema());
    int next =
        versions
            .findFirstByActivityTypeIdOrderByVersionNumberDesc(id)
            .map(v -> v.getVersionNumber() + 1)
            .orElse(1);
    var v =
        versions.saveAndFlush(
            new ActivityTypeVersion(id, next, in.fieldSchema(), actors.current().userId()));
    record(c, "ACTIVITY_VERSION_CREATED", v.getId());
    return view(v);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<VersionView> versions(UUID c, UUID id, Pageable p) {
    p = Pageables.sanitize(p, Sort.by(Sort.Order.desc("versionNumber"), Sort.Order.desc("id")));
    types.findByIdAndCompanyId(id, c).orElseThrow(() -> missing("Activity type"));
    return PageResponse.from(versions.findByActivityTypeId(id, p).map(this::view));
  }

  @Transactional(readOnly = true)
  public ActivityTypeVersion requireVersion(UUID c, UUID id) {
    var v = versions.findById(id).orElseThrow(() -> missing("Activity version"));
    var type =
        types
            .findByIdAndCompanyId(v.getActivityTypeId(), c)
            .orElseThrow(() -> missing("Activity type"));
    if (!type.getStatus().equals("ACTIVE"))
      throw new BusinessRuleException("Activity type is inactive.");
    var latest =
        versions
            .findFirstByActivityTypeIdOrderByVersionNumberDesc(v.getActivityTypeId())
            .orElse(v);
    if (!latest.getId().equals(v.getId()))
      throw new ConflictException(
          "Activity type has a newer version. Reload to use the latest version.");
    return v;
  }

  private void dates(LocalDate start, LocalDate expected, LocalDate end) {
    if (expected != null && expected.isBefore(start) || end != null && end.isBefore(start))
      throw new BusinessRuleException("End dates must not precede start date.");
  }

  private CycleView view(ProductionCycle c) {
    return new CycleView(
        c.getId(),
        c.getSupplierProductId(),
        c.getName(),
        c.getProductionType(),
        c.getLocationId(),
        c.getStartedOn(),
        c.getExpectedEndOn(),
        c.getEndedOn(),
        c.getStatus(),
        c.getVersion());
  }

  private TypeView view(ActivityType t) {
    return new TypeView(t.getId(), t.getCode(), t.getName(), t.getStatus());
  }

  private VersionView view(ActivityTypeVersion v) {
    return new VersionView(
        v.getId(),
        v.getActivityTypeId(),
        v.getVersionNumber(),
        json.readTree(v.getFieldSchema()),
        v.getCreatedAt());
  }

  private ResourceNotFoundException missing(String what) {
    return new ResourceNotFoundException(what + " was not found in this company.");
  }

  private void record(UUID c, String action, UUID id) {
    audit.record(actors.current().userId(), c, null, action, "PRODUCTION", id, Map.of());
  }
}
