package com.supplytrace.modules.admin.api;

import com.supplytrace.modules.admin.api.AdminDtos.*;
import com.supplytrace.modules.admin.application.AdminService;
import com.supplytrace.shared.web.PageResponse;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminController {
  private final AdminService admin;

  @GetMapping("/companies")
  @PreAuthorize("@authz.canSystem('SYSTEM:company.view_all')")
  public PageResponse<CompanyView> companies(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String keyword,
      Pageable page) {
    return admin.companies(status, keyword, page);
  }

  @PostMapping("/companies/{companyId}/suspend")
  @PreAuthorize("@authz.canSystem('SYSTEM:company.suspend')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void suspendCompany(@PathVariable UUID companyId) {
    admin.companyStatus(companyId, false);
  }

  @PostMapping("/companies/{companyId}/reactivate")
  @PreAuthorize("@authz.canSystem('SYSTEM:company.suspend')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reactivateCompany(@PathVariable UUID companyId) {
    admin.companyStatus(companyId, true);
  }

  @GetMapping("/users")
  @PreAuthorize("@authz.canSystem('SYSTEM:user.suspend')")
  public PageResponse<UserView> users(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String keyword,
      Pageable page) {
    return admin.users(status, keyword, page);
  }

  @PostMapping("/users/{userId}/suspend")
  @PreAuthorize("@authz.canSystem('SYSTEM:user.suspend')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void suspendUser(@PathVariable UUID userId) {
    admin.userStatus(userId, false);
  }

  @PostMapping("/users/{userId}/reactivate")
  @PreAuthorize("@authz.canSystem('SYSTEM:user.suspend')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reactivateUser(@PathVariable UUID userId) {
    admin.userStatus(userId, true);
  }

  @GetMapping("/audit-logs")
  @PreAuthorize("@authz.canSystem('SYSTEM:audit.view_all')")
  public PageResponse<AuditView> audits(
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID workspaceId,
      @RequestParam(required = false) UUID actorUserId,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) String entityType,
      @RequestParam(required = false) UUID entityId,
      @RequestParam(required = false) Instant from,
      @RequestParam(required = false) Instant to,
      @RequestParam(required = false) String q,
      Pageable page) {
    return admin.audits(
        new AuditFilter(
            companyId, workspaceId, actorUserId, action, entityType, entityId, from, to, q),
        page);
  }
}
