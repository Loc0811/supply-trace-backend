package com.supplytrace.modules.workspace.api;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.workspace.api.WorkspaceDtos.*;
import com.supplytrace.modules.workspace.application.WorkspaceService;
import com.supplytrace.shared.idempotency.*;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/workspaces")
@Tag(name = "Workspaces")
@RequiredArgsConstructor
public class WorkspaceController {
  private final WorkspaceService workspaces;
  private final IdempotencyService idempotency;
  private final CurrentActorProvider actors;

  @PostMapping
  @PreAuthorize("@authz.canCreateWorkspace()")
  @Idempotent("CREATE_WORKSPACE")
  public ResponseEntity<JsonNode> create(
      @Valid @RequestBody Create input,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return idempotency.execute(
        actors.current().userId(),
        "CREATE_WORKSPACE",
        key,
        input,
        201,
        () -> workspaces.create(input));
  }

  @GetMapping
  @PreAuthorize("isAuthenticated()")
  public PageResponse<Map<String, Object>> list(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String relation,
      Pageable page) {
    return workspaces.list(q, relation, page);
  }

  @GetMapping("/discover")
  @PreAuthorize("isAuthenticated()")
  public PageResponse<Map<String, Object>> discover(
      @RequestParam(required = false) String q, Pageable page) {
    return workspaces.discover(q, page);
  }

  @GetMapping("/my-join-requests")
  @PreAuthorize("isAuthenticated()")
  public PageResponse<Map<String, Object>> myJoinRequests(Pageable page) {
    return workspaces.myJoinRequests(page);
  }

  @PatchMapping("/{workspaceId}")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  public View update(@PathVariable UUID workspaceId, @Valid @RequestBody Update input) {
    return workspaces.update(workspaceId, input);
  }

  @PostMapping("/{workspaceId}/join-requests")
  @PreAuthorize("@authz.canRequestWorkspaceJoin()")
  @ResponseStatus(HttpStatus.CREATED)
  public Created join(@PathVariable UUID workspaceId, @Valid @RequestBody Join input) {
    return workspaces.request(workspaceId, input);
  }

  @GetMapping("/{workspaceId}/join-requests")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  public PageResponse<Map<String, Object>> requests(@PathVariable UUID workspaceId, Pageable page) {
    return workspaces.requests(workspaceId, page);
  }

  @PostMapping("/{workspaceId}/join-requests/{requestId}/approve")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void approve(@PathVariable UUID workspaceId, @PathVariable UUID requestId) {
    workspaces.review(workspaceId, requestId, true);
  }

  @PostMapping("/{workspaceId}/join-requests/{requestId}/reject")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reject(@PathVariable UUID workspaceId, @PathVariable UUID requestId) {
    workspaces.review(workspaceId, requestId, false);
  }

  @GetMapping("/{workspaceId}/companies")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  public PageResponse<Map<String, Object>> companies(
      @PathVariable UUID workspaceId,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String status,
      Pageable page) {
    return workspaces.companies(workspaceId, q, status, page);
  }

  @PutMapping("/{workspaceId}/companies/{workspaceCompanyId}/permissions")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void ceiling(
      @PathVariable UUID workspaceId,
      @PathVariable UUID workspaceCompanyId,
      @Valid @RequestBody Permissions input) {
    workspaces.ceiling(workspaceId, workspaceCompanyId, input.permissions());
  }

  @PostMapping("/{workspaceId}/companies/{workspaceCompanyId}/suspend")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void suspend(@PathVariable UUID workspaceId, @PathVariable UUID workspaceCompanyId) {
    workspaces.companyStatus(workspaceId, workspaceCompanyId, false);
  }

  @PostMapping("/{workspaceId}/companies/{workspaceCompanyId}/remove")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void remove(@PathVariable UUID workspaceId, @PathVariable UUID workspaceCompanyId) {
    workspaces.companyStatus(workspaceId, workspaceCompanyId, true);
  }

  @GetMapping("/{workspaceId}/members")
  @PreAuthorize("@authz.canManageWorkspacePeople(#workspaceId)")
  public PageResponse<Map<String, Object>> members(
      @PathVariable UUID workspaceId,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String status,
      Pageable page) {
    return workspaces.members(workspaceId, q, status, page);
  }

  @GetMapping("/{workspaceId}/my-permissions")
  @PreAuthorize("@authz.canManageWorkspacePeople(#workspaceId)")
  public List<String> myPermissions(@PathVariable UUID workspaceId) {
    return workspaces.myPermissions(workspaceId);
  }

  @PostMapping("/{workspaceId}/members")
  @PreAuthorize("@authz.canManageWorkspacePeople(#workspaceId)")
  @ResponseStatus(HttpStatus.CREATED)
  public Created assign(@PathVariable UUID workspaceId, @Valid @RequestBody AssignMember input) {
    return workspaces.assign(workspaceId, input.companyMembershipId());
  }

  @DeleteMapping("/{workspaceId}/members/{workspaceMembershipId}")
  @PreAuthorize("@authz.canManageWorkspacePeople(#workspaceId)")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void revoke(@PathVariable UUID workspaceId, @PathVariable UUID workspaceMembershipId) {
    workspaces.revoke(workspaceId, workspaceMembershipId);
  }

  @PostMapping("/{workspaceId}/companies/{workspaceCompanyId}/reactivate")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:settings.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reactivate(@PathVariable UUID workspaceId, @PathVariable UUID workspaceCompanyId) {
    workspaces.reactivate(workspaceId, workspaceCompanyId);
  }
}
