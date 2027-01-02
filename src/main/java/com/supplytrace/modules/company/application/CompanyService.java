package com.supplytrace.modules.company.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.access.application.CompanyRoleAssignmentService;
import com.supplytrace.modules.company.api.CompanyDtos.*;
import com.supplytrace.modules.company.domain.*;
import com.supplytrace.modules.company.infrastructure.*;
import com.supplytrace.modules.identity.application.*;
import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.web.PageResponse;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class CompanyService {
  private final CompanyRepository companies;
  private final CompanyOperationsRepository operations;
  private final CurrentActorProvider actors;
  private final IdentityService identity;
  private final AuthorizationService authz;
  private final CompanyRoleAssignmentService companyAssignments;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final StorageService storage;
  private final com.supplytrace.modules.realtime.application.ConnectionRevocations revocations;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<DiscoveryItem> discover(UUID userId, String q, Pageable page) {
    return operations.discover(userId, q, page);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<MyJoinRequest> myJoinRequests(UUID userId, Pageable page) {
    return operations.myJoinRequests(userId, page);
  }

  @Transactional
  public View create(Create input) {
    UUID user = actors.current().userId();
    identity.lockActiveUser(user);
    if (operations.attached(user))
      throw new ConflictException("An account can belong to only one company.");
    Company company = companies.saveAndFlush(new Company(input.name(), input.taxCode(), user));
    UUID member = operations.addMember(company.getId(), user);
    operations.ownerRole(company.getId(), member, user);
    audit.record(
        user, company.getId(), null, "COMPANY_CREATED", "COMPANY", company.getId(), Map.of());
    return view(company);
  }

  @Transactional(readOnly = true)
  public View get(UUID company) {
    return view(
        companies
            .findById(company)
            .orElseThrow(() -> new ResourceNotFoundException("Company was not found.")));
  }

  @Transactional
  public View update(UUID id, Update input) {
    var company = lock(id);
    String old = company.getName();
    if (input.name() != null && input.name().isBlank())
      throw new BusinessRuleException("Company name must not be blank.");
    company.update(input.name(), input.taxCode());
    if (!old.equals(company.getName()))
      outbox.enqueue(
          "COMPANY",
          id,
          "domain.events",
          "COMPANY_RENAMED",
          Map.of("companyId", id, "name", company.getName()));
    audit.record(actors.current().userId(), id, null, "COMPANY_UPDATED", "COMPANY", id, Map.of());
    return view(company);
  }

  @Transactional
  public RequestCreated requestJoin(UUID company, Join input) {
    UUID user = actors.current().userId();
    identity.lockActiveUser(user);
    lock(company);
    if (operations.attached(user))
      throw new ConflictException("Leave the current company before requesting to join another.");
    UUID request = operations.request(company, user, input.message());
    audit.record(
        user, company, null, "COMPANY_JOIN_REQUESTED", "COMPANY_JOIN_REQUEST", request, Map.of());
    outbox.enqueue(
        "COMPANY",
        company,
        "domain.events",
        "COMPANY_JOIN_REQUESTED",
        Map.of("companyId", company, "userId", user, "requestId", request));
    return new RequestCreated(request, "PENDING");
  }

  @Transactional
  public void review(UUID company, UUID request, boolean approve) {
    review(company, request, approve, null);
  }

  @Transactional
  public void review(UUID company, UUID request, boolean approve, Set<UUID> roleIds) {
    var initial = operations.requestRow(company, request, false);
    UUID candidate = (UUID) initial.get("user_id");
    if (approve) identity.lockActiveUser(candidate);
    lock(company);
    authz.require(authz.canCompany(company, "COMPANY:member.manage"));
    var row = operations.requestRow(company, request, true);
    if (!"PENDING".equals(row.get("status")))
      throw new ConflictException("Join request is no longer pending.");
    if (approve) {
      if (operations.attached(candidate))
        throw new ConflictException("Applicant already belongs to a company.");
      UUID membership = operations.addMember(company, candidate);
      if (roleIds != null && !roleIds.isEmpty())
        companyAssignments.assign(company, membership, roleIds, actors.current().userId());
    }
    operations.review(request, approve ? "APPROVED" : "REJECTED", actors.current().userId());
    audit.record(
        actors.current().userId(),
        company,
        null,
        approve ? "COMPANY_JOIN_APPROVED" : "COMPANY_JOIN_REJECTED",
        "COMPANY_JOIN_REQUEST",
        request,
        Map.of());
    if (approve)
      outbox.enqueue(
          "COMPANY",
          company,
          "domain.events",
          "COMPANY_MEMBER_JOINED",
          Map.of("userId", candidate));
    else
      outbox.enqueue(
          "COMPANY",
          company,
          "domain.events",
          "COMPANY_JOIN_REJECTED",
          Map.of("companyId", company, "userId", candidate));
  }

  @Transactional
  public void memberStatus(UUID company, UUID membership, boolean active) {
    var c = lock(company);
    var member = operations.member(company, membership);
    if (c.getOwnerUserId().equals(member.get("user_id")))
      throw new BusinessRuleException("Company owner cannot be suspended.");
    if (member.get("left_at") != null)
      throw new ConflictException("Former employees must submit a new join request.");
    operations.memberStatus(membership, active ? "ACTIVE" : "SUSPENDED");
    if (!active) revocations.user((UUID) member.get("user_id"));
    audit.record(
        actors.current().userId(),
        company,
        null,
        active ? "MEMBER_REACTIVATED" : "MEMBER_SUSPENDED",
        "COMPANY_MEMBERSHIP",
        membership,
        Map.of());
  }

  @Transactional
  public void leave(UUID company) {
    UUID user = actors.current().userId();
    identity.lockActiveUser(user);
    var c = lock(company);
    if (c.getOwnerUserId().equals(user))
      throw new BusinessRuleException("Transfer ownership before leaving the company.");
    operations.memberStatus(operations.currentMembership(company, user), "LEFT");
    revocations.user(user);
    audit.record(user, company, null, "COMPANY_LEFT", "COMPANY", company, Map.of());
  }

  @Transactional
  public void bundle(UUID company, String code, boolean enabled) {
    lock(company);
    if (!Set.of("SUPPLY", "TRANSPORT", "DISTRIBUTION").contains(code))
      throw new BusinessRuleException("Unknown business bundle.");
    if (!enabled && operations.hasOpenWork(company, code))
      throw new BusinessRuleException("This bundle still has active business operations.");
    if (enabled) operations.enable(company, code, actors.current().userId());
    else operations.disable(company, code);
    if (!enabled) revocations.changed();
    audit.record(
        actors.current().userId(),
        company,
        null,
        enabled ? "BUNDLE_ENABLED" : "BUNDLE_DISABLED",
        "COMPANY",
        company,
        Map.of("bundle", code));
  }

  @Transactional(readOnly = true, timeout = 5)
  public List<Map<String, Object>> bundles(UUID company) {
    return operations.bundles(company);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<Map<String, Object>> members(UUID company, Pageable page) {
    return withAvatars(operations.members(company, page));
  }

  private PageResponse<Map<String, Object>> withAvatars(PageResponse<Map<String, Object>> page) {
    var ids =
        page.content().stream()
            .map(row -> (UUID) row.get("avatar_file_id"))
            .filter(Objects::nonNull)
            .toList();
    var urls = storage.presignInlineImages(ids, Duration.ofMinutes(30));
    var content =
        page.content().stream()
            .map(
                row -> {
                  Map<String, Object> copy = new LinkedHashMap<>(row);
                  UUID fileId = (UUID) row.get("avatar_file_id");
                  copy.put("avatar_url", fileId == null ? null : urls.get(fileId));
                  return copy;
                })
            .toList();
    return new PageResponse<>(
        content, page.page(), page.size(), page.totalElements(), page.totalPages(), page.totalCapped());
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<Map<String, Object>> requests(UUID company, Pageable page) {
    return operations.requests(company, page);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void lockForWorkspaceCreation(UUID company) {
    lock(company);
    authz.require(authz.canCompany(company, "COMPANY:workspace.create"));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void lockActiveCompany(UUID company) {
    lock(company);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void lockActiveCompanyWithBundle(UUID company, String bundle) {
    lock(company);
    if (!operations.enabledBundle(company, bundle))
      throw new BusinessRuleException("Company must have the " + bundle + " bundle enabled.");
  }

  private Company lock(UUID id) {
    var company =
        companies
            .lockById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Company was not found."));
    if (company.getStatus() != CompanyStatus.ACTIVE)
      throw new BusinessRuleException("Company is not active.");
    return company;
  }

  private View view(Company c) {
    return new View(
        c.getId(), c.getName(), c.getTaxCode(), c.getOwnerUserId(), c.getStatus().name());
  }
}
