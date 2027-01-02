package com.supplytrace.modules.access.application;

import com.supplytrace.modules.access.api.RoleDtos.*;
import com.supplytrace.modules.access.domain.*;
import com.supplytrace.modules.access.infrastructure.*;
import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.workspace.application.WorkspaceService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.PageResponse;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RoleService {
  private final CompanyRoleRepository companyRoles;
  private final CompanyRoleAssignmentService companyAssignments;
  private final WorkspaceRoleRepository workspaceRoles;
  private final RoleOperationsRepository operations;
  private final AccessQueryRepository queries;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final CompanyService companies;
  private final WorkspaceService workspaces;
  private final AuditLogService audit;
  private final com.supplytrace.modules.realtime.application.ConnectionRevocations revocations;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<View> list(boolean company, UUID id, Pageable page) {
    return operations.list(company, company ? id : authz.participation(id), page);
  }

  @Transactional
  public View create(boolean company, UUID id, Create input) {
    UUID scope = lockScope(company, id);
    Role role =
        company
            ? companyRoles.saveAndFlush(
                new CompanyRole(scope, input.name(), actors.current().userId()))
            : workspaceRoles.saveAndFlush(
                new WorkspaceRole(scope, input.name(), actors.current().userId()));
    record(company, id, "ROLE_CREATED", role.getId());
    return view(role, company);
  }

  @Transactional
  public View update(boolean company, UUID id, UUID roleId, Update input) {
    UUID scope = lockScope(company, id);
    Role role = role(company, scope, roleId);
    protectDefault(role);
    if (input.name() != null && input.name().isBlank())
      throw new BusinessRuleException("Role name must not be blank.");
    // Reactivation is a grant too: stale assigned roles must not bypass current grant limits.
    if (role.getStatus() == RoleStatus.INACTIVE && input.status() == RoleStatus.ACTIVE) {
      validate(company, id, scope, operations.permissions(company, roleId));
    }
    RoleStatus previousStatus = role.getStatus();
    role.update(input.name(), input.status());
    record(company, id, "ROLE_UPDATED", roleId);
    if (input.status() != null && input.status() != previousStatus) revocations.changed();
    return view(role, company);
  }

  @Transactional
  public void permissions(boolean company, UUID id, UUID roleId, Set<String> codes) {
    UUID scope = lockScope(company, id);
    Role role = role(company, scope, roleId);
    protectDefault(role);
    validate(company, id, scope, codes);
    operations.permissions(company, roleId, codes);
    record(company, id, "ROLE_PERMISSIONS_CHANGED", roleId);
    revocations.changed();
  }

  @Transactional
  public void assign(boolean company, UUID id, UUID member, Set<UUID> roles) {
    UUID scope = lockScope(company, id);
    if (company) {
      companyAssignments.assign(id, member, roles, actors.current().userId());
      return;
    }
    operations.workspaceMember(scope, member);
    for (UUID roleId : roles) {
      Role role = role(company, scope, roleId);
      if (role.getStatus() != RoleStatus.ACTIVE)
        throw new BusinessRuleException("Cannot assign an inactive role.");
      validate(company, id, scope, operations.permissions(company, roleId));
    }
    operations.assign(company, scope, member, roles, actors.current().userId());
    record(company, id, "MEMBER_ROLES_CHANGED", member);
    revocations.changed();
  }

  private UUID lockScope(boolean company, UUID id) {
    if (company) {
      companies.lockActiveCompany(id);
      authz.require(authz.canCompany(id, "COMPANY:role.manage"));
      return id;
    }
    workspaces.lockForAccess(id);
    authz.require(authz.canManageWorkspacePeople(id));
    return authz.participation(id);
  }

  private Role role(boolean company, UUID scope, UUID id) {
    if (company) {
      var r =
          companyRoles
              .findById(id)
              .orElseThrow(() -> new ResourceNotFoundException("Role was not found."));
      if (!r.getCompanyId().equals(scope))
        throw new ResourceNotFoundException("Role was not found.");
      return r;
    }
    var r =
        workspaceRoles
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Role was not found."));
    if (!r.getWorkspaceCompanyId().equals(scope))
      throw new ResourceNotFoundException("Role was not found.");
    return r;
  }

  private void validate(boolean company, UUID id, UUID scope, Set<String> codes) {
    if (company) {
      companyAssignments.validatePermissions(id, codes);
      return;
    }
    UUID actorCompany = authz.company().companyId();
    for (String code : codes) {
      if (!queries.validPermission(code, "WORKSPACE"))
        throw new BusinessRuleException("Unknown, inactive or out-of-scope permission.");
      authz.require(queries.withinCeiling(scope, code));
      if ("WORKSPACE:settings.manage".equals(code)
          && !workspaces.ownerCompany(id).equals(actorCompany))
        throw new BusinessRuleException(
            "Workspace settings permission is reserved for the workspace owner company.");
      if (!queries.companyHasBundleForPermission(actorCompany, code))
        throw new BusinessRuleException(
            "Company does not have the required active bundle for permission: " + code);
    }
  }

  private void protectDefault(Role role) {
    if (role instanceof CompanyRole r && r.isSystemDefault())
      throw new BusinessRuleException("Default Company Owner role cannot be edited.");
  }

  private View view(Role r, boolean company) {
    boolean isDefaultOwner = r instanceof CompanyRole c && c.isSystemDefault();
    Set<String> perms =
        isDefaultOwner
            ? operations.effectiveOwnerCompanyPermissions(((CompanyRole) r).getCompanyId())
            : operations.permissions(company, r.getId());
    return new View(r.getId(), r.getName(), r.getStatus().name(), isDefaultOwner, perms);
  }

  private void record(boolean company, UUID id, String action, UUID entity) {
    audit.record(
        actors.current().userId(),
        company ? id : authz.company().companyId(),
        company ? null : id,
        action,
        company ? "COMPANY_ROLE" : "WORKSPACE_ROLE",
        entity,
        Map.of());
  }
}
