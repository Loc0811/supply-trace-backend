package com.supplytrace.modules.access.api;

import com.supplytrace.modules.access.api.RoleDtos.*;
import com.supplytrace.modules.access.application.RoleService;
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
@RequestMapping("/api/v1/companies/{companyId}")
@Tag(name = "Roles")
@PreAuthorize("@authz.canCompany(#companyId,'COMPANY:role.manage')")
@RequiredArgsConstructor
public class CompanyRoleController {
  private final RoleService roles;

  @GetMapping("/roles")
  public PageResponse<View> list(@PathVariable UUID companyId, Pageable page) {
    return roles.list(true, companyId, page);
  }

  @PostMapping("/roles")
  @ResponseStatus(HttpStatus.CREATED)
  public View create(@PathVariable UUID companyId, @Valid @RequestBody Create input) {
    return roles.create(true, companyId, input);
  }

  @PatchMapping("/roles/{roleId}")
  public View update(
      @PathVariable UUID companyId, @PathVariable UUID roleId, @Valid @RequestBody Update input) {
    return roles.update(true, companyId, roleId, input);
  }

  @PutMapping("/roles/{roleId}/permissions")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void permissions(
      @PathVariable UUID companyId,
      @PathVariable UUID roleId,
      @Valid @RequestBody Permissions input) {
    roles.permissions(true, companyId, roleId, input.permissions());
  }

  @PutMapping("/members/{membershipId}/roles")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void assign(
      @PathVariable UUID companyId,
      @PathVariable UUID membershipId,
      @Valid @RequestBody Assignment input) {
    roles.assign(true, companyId, membershipId, input.roleIds());
  }
}
