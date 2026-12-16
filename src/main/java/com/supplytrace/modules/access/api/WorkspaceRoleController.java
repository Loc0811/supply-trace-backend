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
@RequestMapping("/api/v1/workspaces/{workspaceId}")
@Tag(name = "Roles")
@PreAuthorize("@authz.canManageWorkspacePeople(#workspaceId)")
@RequiredArgsConstructor
public class WorkspaceRoleController {
  private final RoleService roles;

  @GetMapping("/roles")
  public PageResponse<View> list(@PathVariable UUID workspaceId, Pageable page) {
    return roles.list(false, workspaceId, page);
  }

  @PostMapping("/roles")
  @ResponseStatus(HttpStatus.CREATED)
  public View create(@PathVariable UUID workspaceId, @Valid @RequestBody Create input) {
    return roles.create(false, workspaceId, input);
  }

  @PatchMapping("/roles/{roleId}")
  public View update(
      @PathVariable UUID workspaceId, @PathVariable UUID roleId, @Valid @RequestBody Update input) {
    return roles.update(false, workspaceId, roleId, input);
  }

  @PutMapping("/roles/{roleId}/permissions")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void permissions(
      @PathVariable UUID workspaceId,
      @PathVariable UUID roleId,
      @Valid @RequestBody Permissions input) {
    roles.permissions(false, workspaceId, roleId, input.permissions());
  }

  @PutMapping("/members/{workspaceMembershipId}/roles")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void assign(
      @PathVariable UUID workspaceId,
      @PathVariable UUID workspaceMembershipId,
      @Valid @RequestBody Assignment input) {
    roles.assign(false, workspaceId, workspaceMembershipId, input.roleIds());
  }
}
