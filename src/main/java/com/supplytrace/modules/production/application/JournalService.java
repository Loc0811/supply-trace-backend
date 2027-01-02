package com.supplytrace.modules.production.application;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.production.api.ProductionDtos.*;
import com.supplytrace.modules.production.domain.*;
import com.supplytrace.modules.production.infrastructure.*;
import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class JournalService {
  private final ProductionJournalRepository journals;
  private final ProductionJournalRevisionRepository revisions;
  private final JournalFilesRepository files;
  private final ProductionService production;
  private final FieldSchemaValidator validator;
  private final StorageService storage;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final com.supplytrace.shared.outbox.OutboxService outbox;
  private final tools.jackson.databind.ObjectMapper json;

  @Transactional
  public JournalView create(UUID company, UUID cycle, JournalInput in) {
    production.lockActiveCycleForJournal(company, cycle);
    validate(company, in);
    var j = journals.saveAndFlush(new ProductionJournal(cycle, actor()));
    var r = saveRevision(j, 1, in, Instant.now());
    record(company, j.getId(), r.getId(), "JOURNAL_CREATED");
    if ("SUBMITTED".equals(in.status()))
      outbox.enqueue(
          "JOURNAL",
          j.getId(),
          "domain.events",
          "JOURNAL_SUBMITTED",
          Map.of("companyId", company, "cycleId", j.getProductionCycleId(), "submittedBy", actor()));
    return view(j);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<JournalView> list(UUID company, UUID cycle, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    production.requireCycle(company, cycle);
    return PageResponse.from(journals.findByProductionCycleId(cycle, page).map(this::view));
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<RevisionView> revisions(UUID company, UUID journalId, Pageable page) {
    page =
        Pageables.sanitize(page, Sort.by(Sort.Order.desc("revisionNumber"), Sort.Order.desc("id")));
    UUID cycle = journals.cycleId(journalId).orElseThrow(this::missing);
    production.requireCycle(company, cycle);
    return PageResponse.from(
        revisions.findByJournalIdOrderByRevisionNumberDesc(journalId, page).map(this::view));
  }

  @Transactional
  public JournalView revise(UUID company, UUID id, JournalInput in) {
    var j = lock(company, id);
    var latest = revisions.findFirstByJournalIdOrderByRevisionNumberDesc(id).orElseThrow();
    if (Set.of("DRAFT", "SUBMITTED").contains(latest.getStatus()))
      throw new ConflictException("Submit/review the pending revision before creating another.");
    if (revisions.findByJournalIdAndPublishedTrue(id).isPresent()
        && (in.amendmentReason() == null || in.amendmentReason().isBlank()))
      throw new BusinessRuleException("Amendment reason is required after publication.");
    validate(company, in);
    var r = saveRevision(j, latest.getRevisionNumber() + 1, in, latest.getOccurredAt());
    record(company, id, r.getId(), "JOURNAL_REVISION_CREATED");
    if ("SUBMITTED".equals(in.status()))
      outbox.enqueue(
          "JOURNAL",
          id,
          "domain.events",
          "JOURNAL_SUBMITTED",
          Map.of("companyId", company, "cycleId", j.getProductionCycleId(), "submittedBy", actor()));
    return view(j);
  }

  @Transactional
  public JournalView submit(UUID company, UUID journal, UUID revision) {
    var j = lock(company, journal);
    var r = revision(journal, revision);
    if (!r.getStatus().equals("DRAFT"))
      throw new ConflictException("Only a draft can be submitted.");
    r.submit(actor());
    record(company, journal, revision, "JOURNAL_SUBMITTED");
    outbox.enqueue(
        "JOURNAL",
        journal,
        "domain.events",
        "JOURNAL_SUBMITTED",
        Map.of("companyId", company, "cycleId", j.getProductionCycleId(), "submittedBy", actor()));
    return view(j);
  }

  @Transactional
  public JournalView review(UUID company, UUID journal, UUID revision, boolean approve, Review in) {
    var j = lock(company, journal);
    var r = revision(journal, revision);
    if (!r.getStatus().equals("SUBMITTED"))
      throw new ConflictException("Only a submitted revision can be reviewed.");
    if (approve) {
      revisions
          .findByJournalIdAndPublishedTrue(journal)
          .ifPresent(ProductionJournalRevision::unpublish);
      revisions.flush();
    }
    r.review(approve, actor(), in.note());
    revisions.flush();
    String event = approve ? "JOURNAL_APPROVED" : "JOURNAL_REJECTED";
    record(company, journal, revision, event);
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("companyId", company);
    payload.put("cycleId", j.getProductionCycleId());
    if (r.getSubmittedBy() != null) payload.put("submittedBy", r.getSubmittedBy());
    outbox.enqueue("JOURNAL", journal, "domain.events", event, payload);
    return view(j);
  }

  private void validate(UUID company, JournalInput in) {
    var v = production.requireVersion(company, in.activityTypeVersionId());
    validator.validateData(json.readTree(v.getFieldSchema()), in.data());
    if (in.fileIds() != null)
      for (UUID file : new HashSet<>(in.fileIds())) storage.requireAvailableFile(file, company, "");
  }

  private ProductionJournalRevision saveRevision(
      ProductionJournal j, int number, JournalInput in, Instant occurredAt) {
    var r =
        revisions.saveAndFlush(
            new ProductionJournalRevision(
                j.getId(),
                number,
                in.activityTypeVersionId(),
                occurredAt,
                in.data(),
                in.status(),
                actor(),
                in.amendmentReason()));
    if (in.fileIds() != null) files.attach(r.getId(), new HashSet<>(in.fileIds()));
    return r;
  }

  private ProductionJournal lock(UUID company, UUID id) {
    UUID cycle = journals.cycleId(id).orElseThrow(this::missing);
    production.lockActiveCycleForJournal(company, cycle);
    var j = journals.lock(id).orElseThrow(() -> missing());
    return j;
  }

  private ProductionJournalRevision revision(UUID journal, UUID id) {
    return revisions.findByIdAndJournalId(id, journal).orElseThrow(() -> missing());
  }

  private JournalView view(ProductionJournal j) {
    return new JournalView(
        j.getId(),
        j.getProductionCycleId(),
        revisions
            .findFirstByJournalIdOrderByRevisionNumberDesc(j.getId())
            .map(this::view)
            .orElse(null),
        revisions.findByJournalIdAndPublishedTrue(j.getId()).map(this::view).orElse(null));
  }

  private RevisionView view(ProductionJournalRevision r) {
    return new RevisionView(
        r.getId(),
        r.getRevisionNumber(),
        r.getActivityTypeVersionId(),
        r.getOccurredAt(),
        json.readTree(r.getData()),
        r.getStatus(),
        r.isPublished(),
        r.getSubmittedBy(),
        r.getReviewedBy(),
        r.getReviewedAt(),
        r.getReviewNote(),
        r.getAmendmentReason(),
        files.files(r.getId()));
  }

  private UUID actor() {
    return actors.current().userId();
  }

  private void record(UUID c, UUID j, UUID r, String action) {
    audit.record(actor(), c, null, action, "JOURNAL", j, Map.of("revisionId", r));
  }

  private ResourceNotFoundException missing() {
    return new ResourceNotFoundException("Journal or revision was not found in this company.");
  }
}
