package com.supplytrace.modules.catalog.api;

import com.supplytrace.modules.catalog.api.CatalogDtos.*;
import com.supplytrace.modules.catalog.application.CatalogService;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.SearchFilters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies/{companyId}/locations")
@Tag(name = "Catalog")
@RequiredArgsConstructor
public class LocationController {
  private final CatalogService catalog;

  @GetMapping
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<LocationView> list(
      @PathVariable UUID companyId, @ModelAttribute SearchFilters.Basic filter, Pageable page) {
    return catalog.locations(companyId, filter, page);
  }

  @PostMapping
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:profile.manage')")
  @ResponseStatus(HttpStatus.CREATED)
  public LocationView create(
      @PathVariable UUID companyId, @Valid @RequestBody LocationCreate input) {
    return catalog.createLocation(companyId, input);
  }

  @PatchMapping("/{locationId}")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:profile.manage')")
  public LocationView update(
      @PathVariable UUID companyId,
      @PathVariable UUID locationId,
      @Valid @RequestBody LocationUpdate input) {
    return catalog.updateLocation(companyId, locationId, input);
  }
}
