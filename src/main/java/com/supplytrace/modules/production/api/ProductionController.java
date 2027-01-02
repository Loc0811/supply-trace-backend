package com.supplytrace.modules.production.api;

import com.supplytrace.modules.production.api.ProductionDtos.*;
import com.supplytrace.modules.production.application.ProductionService;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.SearchFilters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies/{companyId}")
@Tag(name = "Production")
@RequiredArgsConstructor
public class ProductionController {
  private final ProductionService production;

  @GetMapping("/production-cycles")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<CycleView> cycles(
      @PathVariable UUID companyId, @ModelAttribute SearchFilters.Cycle filter, Pageable page) {
    return production.cycles(companyId, filter, page);
  }

  @GetMapping("/production-cycles/{cycleId}")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public CycleView cycle(@PathVariable UUID companyId, @PathVariable UUID cycleId) {
    return production.cycle(companyId, cycleId);
  }

  @PostMapping("/production-cycles")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:cycle.manage')")
  @ResponseStatus(HttpStatus.CREATED)
  public CycleView create(@PathVariable UUID companyId, @Valid @RequestBody CycleCreate input) {
    return production.create(companyId, input);
  }

  @PatchMapping("/production-cycles/{cycleId}")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:cycle.manage')")
  public CycleView update(
      @PathVariable UUID companyId,
      @PathVariable UUID cycleId,
      @Valid @RequestBody CycleUpdate input) {
    return production.update(companyId, cycleId, input);
  }

  @GetMapping("/activity-types")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<TypeView> types(@PathVariable UUID companyId, Pageable page) {
    return production.types(companyId, page);
  }

  @PostMapping("/activity-types")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:cycle.manage')")
  @ResponseStatus(HttpStatus.CREATED)
  public TypeView type(@PathVariable UUID companyId, @Valid @RequestBody TypeCreate input) {
    return production.createType(companyId, input);
  }

  @PatchMapping("/activity-types/{activityTypeId}")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:cycle.manage')")
  public TypeView type(
      @PathVariable UUID companyId,
      @PathVariable UUID activityTypeId,
      @Valid @RequestBody TypeUpdate input) {
    return production.updateType(companyId, activityTypeId, input);
  }

  @GetMapping("/activity-types/{activityTypeId}/versions")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<VersionView> versions(
      @PathVariable UUID companyId, @PathVariable UUID activityTypeId, Pageable page) {
    return production.versions(companyId, activityTypeId, page);
  }

  @PostMapping("/activity-types/{activityTypeId}/versions")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:cycle.manage')")
  @ResponseStatus(HttpStatus.CREATED)
  public VersionView version(
      @PathVariable UUID companyId,
      @PathVariable UUID activityTypeId,
      @Valid @RequestBody VersionCreate input) {
    return production.createVersion(companyId, activityTypeId, input);
  }
}
