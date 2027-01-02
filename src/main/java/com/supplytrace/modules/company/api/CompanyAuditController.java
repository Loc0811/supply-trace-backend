package com.supplytrace.modules.company.api;

import com.supplytrace.modules.admin.api.AdminDtos.*;
import com.supplytrace.modules.admin.application.AdminService;
import com.supplytrace.shared.web.PageResponse;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class CompanyAuditController {
  private final AdminService admin;

  @GetMapping("/api/v1/companies/{companyId}/audit-logs")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:audit.view')")
  public PageResponse<AuditView> list(
      @PathVariable UUID companyId,
      @RequestParam(required = false) UUID workspaceId,
      @RequestParam(required = false) UUID actorUserId,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) String entityType,
      @RequestParam(required = false) UUID entityId,
      @RequestParam(required = false) Instant from,
      @RequestParam(required = false) Instant to,
      @RequestParam(required = false) String q,
      Pageable page) {
    return admin.companyAudits(
        new AuditFilter(
            companyId, workspaceId, actorUserId, action, entityType, entityId, from, to, q),
        page);
  }
}
