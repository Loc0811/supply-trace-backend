package com.supplytrace.modules.certification.application;

import com.supplytrace.modules.certification.api.CertificateDtos.*;
import com.supplytrace.modules.certification.domain.*;
import com.supplytrace.modules.certification.infrastructure.*;
import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.web.PageResponse;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CertificateService {
  private final CertificateRepository certificates;
  private final CertificateRevisionRepository revisions;
  private final CompanyService companies;
  private final StorageService storage;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;

  @Transactional
  public CertificateView create(UUID company, Input in) {
    if (in.scope() == null) throw new BusinessRuleException("Certificate scope is required.");
    companies.lockActiveCompanyWithBundle(company, in.scope());
    validate(company, in);
    var cert = certificates.saveAndFlush(new Certificate(company, actor(), in.scope()));
    saveRevision(cert, 1, in);
    record(company, cert.getId(), "CERTIFICATE_CREATED");
    return view(cert);
  }

  @Transactional(readOnly = true)
  public PageResponse<CertificateView> list(UUID company, Pageable page) {
    return PageResponse.from(certificates.findByCompanyId(company, page).map(this::view));
  }

  @Transactional
  public CertificateView revise(UUID company, UUID id, Input in) {
    var cert = lock(company, id);
    var latest = revisions.findFirstByCertificateIdOrderByRevisionNumberDesc(id).orElseThrow();
    if (Set.of("DRAFT", "SUBMITTED").contains(latest.getReviewStatus()))
      throw new ConflictException("Submit/review the pending revision first.");
    validate(company, in);
    saveRevision(cert, latest.getRevisionNumber() + 1, in);
    record(company, id, "CERTIFICATE_REVISION_CREATED");
    return view(cert);
  }

  @Transactional
  public CertificateView submit(UUID company, UUID id, UUID rev) {
    var cert = lock(company, id);
    var r = revision(id, rev);
    if (!r.getReviewStatus().equals("DRAFT"))
      throw new ConflictException("Only a draft can be submitted.");
    r.submit(actor());
    record(company, id, "CERTIFICATE_SUBMITTED");
    return view(cert);
  }

  @Transactional
  public CertificateView review(UUID company, UUID id, UUID rev, boolean approve, Review in) {
    var cert = lock(company, id);
    var r = revision(id, rev);
    if (!r.getReviewStatus().equals("SUBMITTED"))
      throw new ConflictException("Only a submitted revision can be reviewed.");
    if (approve) {
      revisions.findByCertificateIdAndPublishedTrue(id).ifPresent(CertificateRevision::unpublish);
      revisions.flush();
    }
    r.review(approve, actor(), in.note());
    revisions.flush();
    record(company, id, approve ? "CERTIFICATE_APPROVED" : "CERTIFICATE_REJECTED");
    return view(cert);
  }

  @Transactional
  public CertificateView revoke(UUID company, UUID id, Revoke in) {
    var cert = lock(company, id);
    cert.revoke(in.revocationReason().trim());
    record(company, id, "CERTIFICATE_REVOKED");
    outbox.enqueue(
        "CERTIFICATE", id, "domain.events", "CERTIFICATE_REVOKED", Map.of("companyId", company));
    return view(cert);
  }

  private void validate(UUID company, Input in) {
    if (in.validUntil() != null && in.validUntil().isBefore(in.validFrom()))
      throw new BusinessRuleException("validUntil must not precede validFrom.");
    storage.requireAvailableFile(in.fileId(), company, "");
  }

  private void saveRevision(Certificate cert, int number, Input in) {
    revisions.saveAndFlush(
        new CertificateRevision(
            cert.getId(),
            number,
            in.number(),
            in.name().trim(),
            in.issuer().trim(),
            in.scopeDescription().trim(),
            in.validFrom(),
            in.validUntil(),
            in.fileId(),
            in.status(),
            actor()));
  }

  private Certificate lock(UUID company, UUID id) {
    var cert =
        certificates
            .lock(id)
            .filter(c -> c.getCompanyId().equals(company))
            .orElseThrow(
                () -> new ResourceNotFoundException("Certificate was not found in this company."));
    if (!cert.getStatus().equals("ACTIVE"))
      throw new ConflictException("Only active certificates can change.");
    return cert;
  }

  private CertificateRevision revision(UUID cert, UUID rev) {
    return revisions
        .findByIdAndCertificateId(rev, cert)
        .orElseThrow(
            () -> new ResourceNotFoundException("Revision was not found in this certificate."));
  }

  private CertificateView view(Certificate c) {
    var p = revisions.findByCertificateIdAndPublishedTrue(c.getId()).orElse(null);
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    boolean valid =
        c.getStatus().equals("ACTIVE")
            && p != null
            && !p.getValidFrom().isAfter(today)
            && (p.getValidUntil() == null || !p.getValidUntil().isBefore(today));
    return new CertificateView(
        c.getId(),
        c.getScope(),
        c.getStatus(),
        revisions
            .findFirstByCertificateIdOrderByRevisionNumberDesc(c.getId())
            .map(this::view)
            .orElse(null),
        p == null ? null : view(p),
        valid,
        c.getRevokedAt(),
        c.getRevocationReason());
  }

  private RevisionView view(CertificateRevision r) {
    return new RevisionView(
        r.getId(),
        r.getRevisionNumber(),
        r.getNumber(),
        r.getName(),
        r.getIssuer(),
        r.getScopeDescription(),
        r.getValidFrom(),
        r.getValidUntil(),
        r.getFileId(),
        r.getReviewStatus(),
        r.isPublished(),
        r.getSubmittedBy(),
        r.getReviewedBy(),
        r.getReviewedAt(),
        r.getReviewNote());
  }

  private UUID actor() {
    return actors.current().userId();
  }

  private void record(UUID company, UUID id, String action) {
    audit.record(actor(), company, null, action, "CERTIFICATE", id, Map.of());
  }
}
