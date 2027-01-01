package com.supplytrace.modules.transport.api;

import com.supplytrace.modules.transport.api.VehicleDtos.*;
import com.supplytrace.modules.transport.application.VehicleService;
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
@RequestMapping("/api/v1/companies/{companyId}/vehicles")
@Tag(name = "Transport")
@RequiredArgsConstructor
public class VehicleController {
  private final VehicleService vehicles;

  @GetMapping
  @PreAuthorize(
      "@authz.canCompany(#companyId,'COMPANY:vehicle.manage') or"
          + " @authz.canCompany(#companyId,'COMPANY:transport.dispatch')")
  public PageResponse<View> list(
      @PathVariable UUID companyId, @ModelAttribute SearchFilters.Basic filter, Pageable page) {
    return vehicles.list(companyId, filter, page);
  }

  @PostMapping
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:vehicle.manage')")
  @ResponseStatus(HttpStatus.CREATED)
  public View create(@PathVariable UUID companyId, @Valid @RequestBody Create in) {
    return vehicles.create(companyId, in);
  }

  @PatchMapping("/{vehicleId}")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:vehicle.manage')")
  public View update(
      @PathVariable UUID companyId, @PathVariable UUID vehicleId, @Valid @RequestBody Update in) {
    return vehicles.update(companyId, vehicleId, in);
  }
}
