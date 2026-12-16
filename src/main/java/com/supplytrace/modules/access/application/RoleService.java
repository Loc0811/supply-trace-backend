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
  private final WorkspaceRoleRepository workspaceRoles;
  private final RoleOperationsRepository operations;
  private final AccessQueryRepository queries;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final CompanyService companies;
  private final WorkspaceService workspaces;
  private final AuditLogService audit;

  @Transactional(readOnly = true)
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
    role.update(input.name(), input.status());
    record(company, id, "ROLE_UPDATED", roleId);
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
  }

  @Transactional
  public void assign(boolean company, UUID id, UUID member, Set<UUID> roles) {
    UUID scope = lockScope(company, id);
    boolean owner = false;
    if (company) {
      UUID user = operations.companyMember(id, member);
      owner = operations.owner(id).equals(user);
    } else operations.workspaceMember(scope, member);
    boolean retainsOwner = false;
    for (UUID roleId : roles) {
      Role role = role(company, scope, roleId);
      if (role.getStatus() != RoleStatus.ACTIVE)
        throw new BusinessRuleException("Cannot assign an inactive role.");
      validate(company, id, scope, operations.permissions(company, roleId));
      if (role instanceof CompanyRole r && r.isSystemDefault()) retainsOwner = true;
    }
    if (owner && !retainsOwner)
      throw new BusinessRuleException("Company owner must retain the default owner role.");
    operations.assign(company, scope, member, roles, actors.current().userId());
    record(company, id, "MEMBER_ROLES_CHANGED", member);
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
    for (String code : codes) {
      if (!queries.validPermission(code, company ? "COMPANY" : "WORKSPACE"))
        throw new BusinessRuleException("Unknown, inactive or out-of-scope permission.");
      if (company) authz.require(authz.canCompany(id, code));
      else authz.require(queries.withinCeiling(scope, code));
    }
  }

  private void protectDefault(Role role) {
    if (role instanceof CompanyRole r && r.isSystemDefault())
      throw new BusinessRuleException("Default Company Owner role cannot be edited.");
  }

  private View view(Role r, boolean company) {
    return new View(
        r.getId(),
        r.getName(),
        r.getStatus().name(),
        r instanceof CompanyRole c && c.isSystemDefault(),
        operations.permissions(company, r.getId()));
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
