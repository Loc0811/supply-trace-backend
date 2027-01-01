package com.supplytrace.modules.company.api;

import com.supplytrace.modules.company.api.CompanyDtos.*;
import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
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
@RequestMapping("/api/v1/companies")
@Tag(name = "Companies")
@RequiredArgsConstructor
public class CompanyController {
  private final CompanyService companies;
  private final IdempotencyService idempotency;
  private final CurrentActorProvider actors;

  @GetMapping("/discover")
  @PreAuthorize("isAuthenticated()")
  public PageResponse<DiscoveryItem> discover(
      @RequestParam(required = false) String q, Pageable page) {
    return companies.discover(actors.current().userId(), q, page);
  }

  @GetMapping("/my-join-requests")
  @PreAuthorize("isAuthenticated()")
  public PageResponse<MyJoinRequest> myJoinRequests(Pageable page) {
    return companies.myJoinRequests(actors.current().userId(), page);
  }

  @PostMapping
  @PreAuthorize("isAuthenticated()")
  @Idempotent("CREATE_COMPANY")
  public ResponseEntity<JsonNode> create(
      @Valid @RequestBody Create input,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return idempotency.execute(
        actors.current().userId(),
        "CREATE_COMPANY",
        key,
        input,
        201,
        () -> companies.create(input));
  }

  @GetMapping("/{companyId}")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public View get(@PathVariable UUID companyId) {
    return companies.get(companyId);
  }

  @PatchMapping("/{companyId}")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:profile.manage')")
  public View update(@PathVariable UUID companyId, @Valid @RequestBody Update input) {
    return companies.update(companyId, input);
  }

  @PostMapping("/{companyId}/join-requests")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.CREATED)
  public RequestCreated join(@PathVariable UUID companyId, @Valid @RequestBody Join input) {
    return companies.requestJoin(companyId, input);
  }

  @GetMapping("/{companyId}/join-requests")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:member.manage')")
  public PageResponse<Map<String, Object>> requests(@PathVariable UUID companyId, Pageable page) {
    return companies.requests(companyId, page);
  }

  @PostMapping("/{companyId}/join-requests/{requestId}/approve")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:member.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void approve(
      @PathVariable UUID companyId,
      @PathVariable UUID requestId,
      @RequestBody(required = false) @Valid ApproveJoinRequest input) {
    companies.review(companyId, requestId, true, input == null ? null : input.roleIds());
  }

  @PostMapping("/{companyId}/join-requests/{requestId}/reject")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:member.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reject(@PathVariable UUID companyId, @PathVariable UUID requestId) {
    companies.review(companyId, requestId, false);
  }

  @GetMapping("/{companyId}/members")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:member.manage')")
  public PageResponse<Map<String, Object>> members(@PathVariable UUID companyId, Pageable page) {
    return companies.members(companyId, page);
  }

  @PostMapping("/{companyId}/members/{membershipId}/suspend")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:member.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void suspend(@PathVariable UUID companyId, @PathVariable UUID membershipId) {
    companies.memberStatus(companyId, membershipId, false);
  }

  @PostMapping("/{companyId}/members/{membershipId}/reactivate")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:member.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reactivate(@PathVariable UUID companyId, @PathVariable UUID membershipId) {
    companies.memberStatus(companyId, membershipId, true);
  }

  @PostMapping("/{companyId}/leave")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void leave(@PathVariable UUID companyId) {
    companies.leave(companyId);
  }

  @GetMapping("/{companyId}/bundles")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:bundle.manage')")
  public List<Map<String, Object>> bundles(@PathVariable UUID companyId) {
    return companies.bundles(companyId);
  }

  @PostMapping("/{companyId}/bundles/{bundleCode}/enable")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:bundle.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void enable(@PathVariable UUID companyId, @PathVariable String bundleCode) {
    companies.bundle(companyId, bundleCode, true);
  }

  @PostMapping("/{companyId}/bundles/{bundleCode}/disable")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:bundle.manage')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void disable(@PathVariable UUID companyId, @PathVariable String bundleCode) {
    companies.bundle(companyId, bundleCode, false);
  }
}
