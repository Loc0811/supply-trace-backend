package com.supplytrace.modules.catalog.api;

import com.supplytrace.modules.catalog.api.CatalogDtos.*;
import com.supplytrace.modules.catalog.application.CatalogService;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/units")
@Tag(name = "Catalog")
@RequiredArgsConstructor
public class UnitController {
  private final CatalogService catalog;

  @GetMapping
  @PreAuthorize("isAuthenticated()")
  public PageResponse<UnitView> list(Pageable page) {
    return catalog.units(page);
  }

  @PostMapping
  @PreAuthorize("@authz.canSystem('SYSTEM:unit.manage')")
  @ResponseStatus(HttpStatus.CREATED)
  public UnitView create(@Valid @RequestBody UnitCreate input) {
    return catalog.createUnit(input);
  }

  @PatchMapping("/{unitId}")
  @PreAuthorize("@authz.canSystem('SYSTEM:unit.manage')")
  public UnitView update(@PathVariable UUID unitId, @Valid @RequestBody UnitUpdate input) {
    return catalog.updateUnit(unitId, input);
  }
}
