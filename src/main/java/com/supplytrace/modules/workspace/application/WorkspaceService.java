package com.supplytrace.modules.workspace.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.access.application.PermissionCatalogService;
import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.modules.workspace.api.WorkspaceDtos.*;
import com.supplytrace.modules.workspace.domain.*;
import com.supplytrace.modules.workspace.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.web.PageResponse;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WorkspaceService {
  private final WorkspaceRepository workspaces;
  private final WorkspaceOperationsRepository operations;
  private final CompanyService companies;
  private final AuthorizationService authz;
  private final PermissionCatalogService permissions;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final StorageService storage;
  private final com.supplytrace.modules.realtime.application.ConnectionRevocations revocations;

  @Transactional
  public View create(Create input) {
    var company = authz.company();
    companies.lockForWorkspaceCreation(company.companyId());
    var workspace =
        workspaces.saveAndFlush(
            new Workspace(
                company.companyId(), input.name(), input.description(), actors.current().userId()));
    UUID participation = operations.addCompany(workspace.getId(), company.companyId());
    operations.initializeOwner(
        participation, company.companyId(), company.membershipId(), actors.current().userId());
    record(workspace.getId(), "WORKSPACE_CREATED", workspace.getId());
    return view(workspace);
  }

  @Transactional
  public View update(UUID id, Update input) {
    var w = lock(id);
    String old = w.getName();
    if (input.name() != null && input.name().isBlank())
      throw new BusinessRuleException("Workspace name must not be blank.");
    w.update(input.name(), input.description());
    if (!old.equals(w.getName()))
      outbox.enqueue(
          "WORKSPACE",
          id,
          "domain.events",
          "WORKSPACE_RENAMED",
          Map.of("workspaceId", id, "name", w.getName()));
    record(id, "WORKSPACE_UPDATED", id);
    return view(w);
  }

  @Transactional
  public Created request(UUID workspace, Join input) {
    var company = authz.company();
    companies.lockActiveCompany(company.companyId());
    lock(workspace);
    if (operations.pendingRequest(workspace, company.companyId()))
      throw new ConflictException("A pending join request already exists for this workspace.");
    if (operations.participating(company.companyId(), workspace))
      throw new ConflictException("Company is already participating or suspended.");
    UUID request =
        operations.request(
            workspace, company.companyId(), actors.current().userId(), input.message());
    record(workspace, "WORKSPACE_JOIN_REQUESTED", request);
    outbox.enqueue(
        "WORKSPACE",
        workspace,
        "domain.events",
        "WORKSPACE_JOIN_REQUESTED",
        Map.of("workspaceId", workspace, "companyId", company.companyId(), "requestId", request));
    return new Created(request, "PENDING");
  }

  @Transactional
  public void review(UUID workspace, UUID request, boolean approve) {
    var initial = operations.request(workspace, request, false);
    UUID applicant = (UUID) initial.get("company_id");
    if (approve) companies.lockActiveCompany(applicant);
    lock(workspace);
    var row = operations.request(workspace, request, true);
    if (!"PENDING".equals(row.get("status")))
      throw new ConflictException("Request is no longer pending.");
    if (approve) {
      UUID participation = operations.approve(workspace, applicant);
      operations
          .activeCompanyMember(applicant, (UUID) row.get("requested_by"))
          .ifPresent(
              member ->
                  operations.ensureMember(
                      participation, applicant, member, actors.current().userId()));
    }
    operations.review(request, approve, actors.current().userId());
    String event = approve ? "WORKSPACE_JOIN_APPROVED" : "WORKSPACE_JOIN_REJECTED";
    record(workspace, event, request);
    outbox.enqueue(
        "WORKSPACE",
        workspace,
        "domain.events",
        event,
        Map.of("workspaceId", workspace, "companyId", applicant, "requestId", request));
  }

  @Transactional
  public void ceiling(UUID workspace, UUID participation, Set<String> codes) {
    var w = lock(workspace);
    var company = operations.company(workspace, participation);
    if (!"ACTIVE".equals(company.get("status")))
      throw new BusinessRuleException("Company must be active in this workspace.");
    UUID targetCompanyId = (UUID) company.get("company_id");
    if (!w.getOwnerCompanyId().equals(targetCompanyId)
        && codes.contains("WORKSPACE:settings.manage"))
      throw new BusinessRuleException(
          "Workspace settings permission is reserved for the workspace owner company.");
    for (String code : codes) {
      permissions.requireValid(code, "WORKSPACE");
      if (!authz.companyHasBundleForPermission(targetCompanyId, code))
        throw new BusinessRuleException(
            "Target company does not have the required active bundle for permission: " + code);
    }
    if (w.getOwnerCompanyId().equals(targetCompanyId)
        && !codes.contains("WORKSPACE:settings.manage"))
      throw new BusinessRuleException("Owner company must retain workspace settings permission.");
    operations.ceiling(participation, codes, actors.current().userId());
    record(workspace, "WORKSPACE_CEILING_CHANGED", participation);
    revocations.changed();
  }

  @Transactional
  public void reactivate(UUID workspace, UUID participation) {
    UUID companyId = operations.participantCompanyId(workspace, participation);
    // Match join/approval lock order: Company -> Workspace -> Participation.
    companies.lockActiveCompany(companyId);
    lock(workspace);
    var company = operations.company(workspace, participation);
    if (!"SUSPENDED".equals(company.get("status")))
      throw new ConflictException(
          "Only suspended participants can be reactivated; former partners must rejoin.");
    operations.reactivate(participation);
    record(workspace, "WORKSPACE_COMPANY_REACTIVATED", participation);
  }

  @Transactional(readOnly = true)
  public void requireOwnedWorkspace(UUID workspace, UUID company) {
    var w =
        workspaces
            .findById(workspace)
            .orElseThrow(() -> new ResourceNotFoundException("Workspace was not found."));
    if (!w.getOwnerCompanyId().equals(company) || w.getStatus() != WorkspaceStatus.ACTIVE)
      throw new ResourceNotFoundException("Active workspace owned by this company was not found.");
  }

  @Transactional
  public void companyStatus(UUID workspace, UUID participation, boolean remove) {
    var w = lock(workspace);
    var company = operations.company(workspace, participation);
    if (w.getOwnerCompanyId().equals(company.get("company_id")))
      throw new BusinessRuleException("Cannot suspend or remove the owner company.");
    operations.companyStatus(participation, remove);
    revocations.participation(participation);
    record(
        workspace,
        remove ? "WORKSPACE_COMPANY_REMOVED" : "WORKSPACE_COMPANY_SUSPENDED",
        participation);
  }

  @Transactional
  public Created assign(UUID workspace, UUID employee) {
    var c = authz.company();
    companies.lockActiveCompany(c.companyId());
    lock(workspace);
    UUID participant = authz.participation(workspace);
    operations.requireEmployee(c.companyId(), employee);
    UUID id = operations.addMember(participant, c.companyId(), employee, actors.current().userId());
    record(workspace, "WORKSPACE_MEMBER_ASSIGNED", id);
    return new Created(id, "ACTIVE");
  }

  @Transactional
  public void revoke(UUID workspace, UUID member) {
    lock(workspace);
    operations.revokeMember(authz.participation(workspace), member);
    revocations.workspaceMember(member);
    record(workspace, "WORKSPACE_MEMBER_REVOKED", member);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<Map<String, Object>> list(String q, String relation, Pageable page) {
    var c = authz.company();
    boolean canManagePeople = authz.canCompany(c.companyId(), "COMPANY:workspace.join");
    return operations.list(c.companyId(), c.membershipId(), canManagePeople, q, relation, page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<Map<String, Object>> discover(String q, Pageable page) {
    return operations.discover(authz.company().companyId(), q, page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<Map<String, Object>> myJoinRequests(Pageable page) {
    return operations.myJoinRequests(authz.company().companyId(), page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<Map<String, Object>> companies(
      UUID id, String q, String status, Pageable page) {
    return operations.companies(id, q, status, page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public List<String> myPermissions(UUID workspace) {
    UUID companyId = authz.company().companyId();
    UUID participation = authz.participation(workspace);
    boolean isOwner = ownerCompany(workspace).equals(companyId);
    return operations.permissions(participation).stream()
        .filter(code -> !"WORKSPACE:settings.manage".equals(code) || isOwner)
        .filter(code -> authz.companyHasBundleForPermission(companyId, code))
        .toList();
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<Map<String, Object>> requests(UUID id, Pageable page) {
    return operations.requests(id, page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<Map<String, Object>> members(
      UUID id, String q, String status, Pageable page) {
    var result = operations.members(authz.participation(id), q, status, page);
    var ids =
        result.content().stream()
            .map(row -> (UUID) row.get("avatar_file_id"))
            .filter(Objects::nonNull)
            .toList();
    var urls = storage.presignInlineImages(ids, Duration.ofMinutes(30));
    var content =
        result.content().stream()
            .map(
                row -> {
                  Map<String, Object> copy = new LinkedHashMap<>(row);
                  UUID fileId = (UUID) row.get("avatar_file_id");
                  copy.put("avatar_url", fileId == null ? null : urls.get(fileId));
                  return copy;
                })
            .toList();
    return new PageResponse<>(
        content,
        result.page(),
        result.size(),
        result.totalElements(),
        result.totalPages(),
        result.totalCapped());
  }

  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
  public void lockForAccess(UUID workspace) {
    lock(workspace);
  }

  /** Caller holds the workspace lock so suspension/removal cannot race this check. */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
  public void requireActiveParticipant(UUID workspace, UUID company) {
    if (!operations.activeParticipant(workspace, company))
      throw new BusinessRuleException("Supplier company must be active in this workspace.");
  }

  private Workspace lock(UUID id) {
    var w =
        workspaces
            .lockById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Workspace was not found."));
    if (w.getStatus() != WorkspaceStatus.ACTIVE)
      throw new BusinessRuleException("Workspace is not active.");
    return w;
  }

  private View view(Workspace w) {
    return new View(
        w.getId(), w.getOwnerCompanyId(), w.getName(), w.getDescription(), w.getStatus().name());
  }

  private void record(UUID workspace, String action, UUID entity) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        workspace,
        action,
        "WORKSPACE",
        entity,
        Map.of());
  }

  @Transactional(readOnly = true)
  public UUID ownerCompany(UUID workspace) {
    var w =
        workspaces
            .findById(workspace)
            .orElseThrow(() -> new ResourceNotFoundException("Workspace was not found."));
    if (w.getStatus() != WorkspaceStatus.ACTIVE)
      throw new BusinessRuleException("Workspace is not active.");
    return w.getOwnerCompanyId();
  }
}
