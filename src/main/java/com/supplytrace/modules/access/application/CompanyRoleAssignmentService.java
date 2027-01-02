package com.supplytrace.modules.access.application;

import com.supplytrace.modules.access.domain.RoleStatus;
import com.supplytrace.modules.access.infrastructure.AccessQueryRepository;
import com.supplytrace.modules.access.infrastructure.CompanyRoleRepository;
import com.supplytrace.modules.access.infrastructure.RoleOperationsRepository;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.BusinessRuleException;
import com.supplytrace.shared.exception.ResourceNotFoundException;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Callers hold the company lock; assignment must commit with the surrounding business operation.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class CompanyRoleAssignmentService {
  private final CompanyRoleRepository roles;
  private final RoleOperationsRepository operations;
  private final AccessQueryRepository queries;
  private final AuthorizationService authz;
  private final AuditLogService audit;
  private final com.supplytrace.modules.realtime.application.ConnectionRevocations revocations;

  public void assign(UUID company, UUID membership, Set<UUID> roleIds, UUID actor) {
    authz.require(authz.canCompany(company, "COMPANY:role.manage"));
    UUID user = operations.companyMember(company, membership);
    boolean owner = operations.owner(company).equals(user);
    boolean retainsOwner = false;
    for (UUID roleId : new TreeSet<>(roleIds)) {
      var role =
          roles
              .findById(roleId)
              .filter(r -> r.getCompanyId().equals(company))
              .orElseThrow(() -> new ResourceNotFoundException("Role was not found."));
      if (role.getStatus() != RoleStatus.ACTIVE)
        throw new BusinessRuleException("Cannot assign an inactive role.");
      validatePermissions(company, operations.permissions(true, roleId));
      if (!owner && role.isSystemDefault())
        throw new BusinessRuleException(
            "Default Company Owner role can only be assigned to the company owner.");
      if (role.isSystemDefault()) retainsOwner = true;
    }
    if (owner && !retainsOwner)
      throw new BusinessRuleException("Company owner must retain the default owner role.");
    operations.assign(true, company, membership, roleIds, actor);
    audit.record(
        actor, company, null, "MEMBER_ROLES_CHANGED", "COMPANY_ROLE", membership, Map.of());
    revocations.changed();
  }

  public void validatePermissions(UUID company, Set<String> codes) {
    for (String code : codes) {
      if (!queries.validPermission(code, "COMPANY"))
        throw new BusinessRuleException("Unknown, inactive or out-of-scope permission.");
      authz.require(authz.canCompany(company, code));
    }
  }
}
