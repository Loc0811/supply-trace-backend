package com.supplytrace.modules.certification.api;

import com.supplytrace.modules.certification.api.CertificateDtos.*;
import com.supplytrace.modules.certification.application.CertificateService;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.SearchFilters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies/{companyId}/certificates")
@Tag(name = "Certification")
@RequiredArgsConstructor
public class CertificateController {
  private final CertificateService certificates;

  @GetMapping
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<CertificateView> list(
      @PathVariable UUID companyId,
      @ModelAttribute SearchFilters.Certificate filter,
      Pageable page) {
    return certificates.list(companyId, filter, page);
  }

  @PostMapping
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:certificate.submit')")
  @ResponseStatus(HttpStatus.CREATED)
  public CertificateView create(@PathVariable UUID companyId, @Valid @RequestBody Input input) {
    return certificates.create(companyId, input);
  }

  @PostMapping("/{certId}/revisions")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:certificate.submit')")
  @ResponseStatus(HttpStatus.CREATED)
  public CertificateView revise(
      @PathVariable UUID companyId, @PathVariable UUID certId, @Valid @RequestBody Input input) {
    return certificates.revise(companyId, certId, input);
  }

  @PostMapping("/{certId}/revisions/{revId}/submit")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:certificate.submit')")
  public CertificateView submit(
      @PathVariable UUID companyId, @PathVariable UUID certId, @PathVariable UUID revId) {
    return certificates.submit(companyId, certId, revId);
  }

  @PostMapping("/{certId}/revisions/{revId}/approve")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:certificate.approve')")
  public CertificateView approve(
      @PathVariable UUID companyId,
      @PathVariable UUID certId,
      @PathVariable UUID revId,
      @Valid @RequestBody(required = false) Review input) {
    return certificates.review(
        companyId, certId, revId, true, input == null ? new Review(null) : input);
  }

  @PostMapping("/{certId}/revisions/{revId}/reject")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:certificate.approve')")
  public CertificateView reject(
      @PathVariable UUID companyId,
      @PathVariable UUID certId,
      @PathVariable UUID revId,
      @Valid @RequestBody(required = false) Review input) {
    return certificates.review(
        companyId, certId, revId, false, input == null ? new Review(null) : input);
  }

  @PostMapping("/{certId}/revoke")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:certificate.approve')")
  public CertificateView revoke(
      @PathVariable UUID companyId, @PathVariable UUID certId, @Valid @RequestBody Revoke input) {
    return certificates.revoke(companyId, certId, input);
  }
}
