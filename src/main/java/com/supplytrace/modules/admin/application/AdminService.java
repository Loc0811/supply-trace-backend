package com.supplytrace.modules.admin.application;

import com.supplytrace.modules.admin.api.AdminDtos.*;
import com.supplytrace.modules.admin.infrastructure.AdminQueryRepository;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.identity.infrastructure.AuthSessionRepository;
import com.supplytrace.modules.realtime.application.ConnectionRevocations;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.PageResponse;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminService {
  private final AdminQueryRepository queries;
  private final JdbcTemplate jdbc;
  private final CurrentActorProvider actors;
  private final AuthSessionRepository sessions;
  private final ConnectionRevocations revocations;
  private final AuditLogService audit;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<CompanyView> companies(String status, String keyword, Pageable page) {
    return queries.companies(status, keyword, page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<UserView> users(String status, String keyword, Pageable page) {
    return queries.users(status, keyword, page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<AuditView> audits(AuditFilter filter, Pageable page) {
    return queries.audits(filter, page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<AuditView> companyAudits(AuditFilter filter, Pageable page) {
    return queries.companyAudits(filter, page);
  }

  @Transactional
  public void companyStatus(UUID company, boolean active) {
    var rows = jdbc.queryForList("select status from companies where id=? for update", company);
    if (rows.isEmpty()) throw new ResourceNotFoundException("Company was not found.");
    jdbc.update(
        "update companies set status=?,updated_at=clock_timestamp(),version=version+1 where id=?",
        active ? "ACTIVE" : "SUSPENDED",
        company);
    if (!active) revocations.company(company);
    audit.record(
        actors.current().userId(),
        company,
        null,
        active ? "COMPANY_REACTIVATED" : "COMPANY_SUSPENDED",
        "COMPANY",
        company,
        Map.of());
  }

  @Transactional
  public void userStatus(UUID user, boolean active) {
    if (!active && user.equals(actors.current().userId()))
      throw new BusinessRuleException("You cannot suspend your own account.");
    if (jdbc.queryForList("select id from users where id=? for update", user).isEmpty())
      throw new ResourceNotFoundException("User was not found.");
    jdbc.update(
        "update users set status=?,updated_at=clock_timestamp(),version=version+1 where id=?",
        active ? "ACTIVE" : "SUSPENDED",
        user);
    if (!active) {
      sessions.revokeAllWithReason(user, "ADMIN_REVOKE");
      revocations.user(user);
    }
    audit.record(
        actors.current().userId(),
        null,
        null,
        active ? "USER_REACTIVATED" : "USER_SUSPENDED",
        "USER",
        user,
        Map.of());
  }
}
