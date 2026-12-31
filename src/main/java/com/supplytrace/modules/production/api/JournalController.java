package com.supplytrace.modules.production.api;

import com.supplytrace.modules.production.api.ProductionDtos.*;
import com.supplytrace.modules.production.application.JournalService;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies/{companyId}")
@Tag(name = "Production")
@RequiredArgsConstructor
public class JournalController {
  private final JournalService journals;

  @PostMapping("/production-cycles/{cycleId}/journals")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:journal.submit')")
  @ResponseStatus(HttpStatus.CREATED)
  public JournalView create(
      @PathVariable UUID companyId,
      @PathVariable UUID cycleId,
      @Valid @RequestBody JournalInput input) {
    return journals.create(companyId, cycleId, input);
  }

  @GetMapping("/production-cycles/{cycleId}/journals")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<JournalView> list(
      @PathVariable UUID companyId, @PathVariable UUID cycleId, Pageable page) {
    return journals.list(companyId, cycleId, page);
  }

  @GetMapping("/journals/{journalId}/revisions")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<RevisionView> revisions(
      @PathVariable UUID companyId, @PathVariable UUID journalId, Pageable page) {
    return journals.revisions(companyId, journalId, page);
  }

  @PostMapping("/journals/{journalId}/revisions")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:journal.submit')")
  @ResponseStatus(HttpStatus.CREATED)
  public JournalView revise(
      @PathVariable UUID companyId,
      @PathVariable UUID journalId,
      @Valid @RequestBody JournalInput input) {
    return journals.revise(companyId, journalId, input);
  }

  @PostMapping("/journals/{journalId}/revisions/{revisionId}/submit")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:journal.submit')")
  public JournalView submit(
      @PathVariable UUID companyId, @PathVariable UUID journalId, @PathVariable UUID revisionId) {
    return journals.submit(companyId, journalId, revisionId);
  }

  @PostMapping("/journals/{journalId}/revisions/{revisionId}/approve")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:journal.approve')")
  public JournalView approve(
      @PathVariable UUID companyId,
      @PathVariable UUID journalId,
      @PathVariable UUID revisionId,
      @Valid @RequestBody(required = false) Review input) {
    return journals.review(
        companyId, journalId, revisionId, true, input == null ? new Review(null) : input);
  }

  @PostMapping("/journals/{journalId}/revisions/{revisionId}/reject")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:journal.approve')")
  public JournalView reject(
      @PathVariable UUID companyId,
      @PathVariable UUID journalId,
      @PathVariable UUID revisionId,
      @Valid @RequestBody(required = false) Review input) {
    return journals.review(
        companyId, journalId, revisionId, false, input == null ? new Review(null) : input);
  }
}
