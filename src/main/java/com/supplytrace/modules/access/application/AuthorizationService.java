package com.supplytrace.modules.access.application;

import com.supplytrace.modules.access.domain.CompanyActor;
import com.supplytrace.modules.access.infrastructure.AccessQueryRepository;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service("authz")
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AuthorizationService {
  private final AccessQueryRepository queries;
  private final CurrentActorProvider actors;

  public Set<UUID> usersForCompany(UUID company, String code) {
    return queries.usersForCompany(company, code);
  }

  public Set<UUID> usersForWorkspace(UUID workspace, String code, boolean ownerOnly) {
    return queries.usersForWorkspace(workspace, code, ownerOnly);
  }

  public boolean userCanCompany(UUID user, UUID company, String code) {
    return queries.company(user, company, code);
  }

  public boolean canSystem(String code) {
    return queries.system(actors.current().userId(), code);
  }

  public boolean canCompany(UUID company, String code) {
    return queries.company(actors.current().userId(), company, code);
  }

  public boolean canWorkspace(UUID workspace, String code) {
    return queries.workspace(actors.current().userId(), workspace, code);
  }

  public boolean canManageWorkspaceSettings(UUID workspace) {
    return queries.workspaceOwner(actors.current().userId(), workspace, "WORKSPACE:settings.manage");
  }

  public boolean companyHasBundleForPermission(UUID company, String code) {
    return queries.companyHasBundleForPermission(company, code);
  }

  public boolean isCompanyMember(UUID company) {
    return queries.member(actors.current().userId(), company);
  }

  public CompanyActor company() {
    return queries
        .currentCompany(actors.current().userId())
        .orElseThrow(() -> new AccessDeniedException("Active company membership is required."));
  }

  public UUID participation(UUID workspace) {
    return queries
        .participation(company().companyId(), workspace)
        .orElseThrow(() -> new AccessDeniedException("Company is not active in this workspace."));
  }

  public boolean canManageWorkspacePeople(UUID workspace) {
    var c = company();
    return queries.participation(c.companyId(), workspace).isPresent()
        && canCompany(c.companyId(), "COMPANY:workspace.join");
  }

  public boolean canRequestWorkspaceJoin() {
    var c = company();
    return canCompany(c.companyId(), "COMPANY:workspace.join");
  }

  public boolean canCreateWorkspace() {
    var c = company();
    return canCompany(c.companyId(), "COMPANY:workspace.create");
  }

  public void require(boolean condition) {
    if (!condition) throw new AccessDeniedException("Access is denied.");
  }

  public boolean isWorkspaceCompanyMember(UUID workspace) {
    return queries.workspaceCompanyMember(actors.current().userId(), workspace);
  }
}
