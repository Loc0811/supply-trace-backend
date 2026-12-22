package com.supplytrace.modules.trace.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.trace.api.TraceDtos.*;
import com.supplytrace.modules.trace.domain.TracePublication;
import com.supplytrace.modules.trace.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class TracePublicationService {
  private final TracePublicationRepository publications;
  private final TraceQueries queries;
  private final TraceSnapshotBuilder snapshots;
  private final TracePublicCache cache;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final ObjectMapper json;
  private static final SecureRandom RANDOM = new SecureRandom();

  @Value("${app.trace.public-base-url}")
  private String publicBaseUrl;

  @Transactional
  public Publication publish(UUID workspace, UUID batch) {
    var c = lock(workspace, batch);
    var p =
        publications
            .findByBatchId(batch)
            .orElseGet(
                () -> {
                  byte[] bytes = new byte[32];
                  RANDOM.nextBytes(bytes);
                  return new TracePublication(
                      batch, Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
                });
    p.publish(
        json.writeValueAsString(snapshots.build(c)), actors.current().userId(), Instant.now());
    publications.saveAndFlush(p);
    changed(workspace, p);
    return view(p);
  }

  @Transactional
  public Publication status(UUID workspace, UUID batch, boolean resume) {
    lock(workspace, batch, resume);
    var p =
        publications
            .findByBatchId(batch)
            .orElseThrow(() -> new ResourceNotFoundException("Trace publication was not found."));
    p.status(resume ? "PUBLISHED" : "SUSPENDED", Instant.now());
    publications.flush();
    changed(workspace, p);
    return view(p);
  }

  @Transactional(readOnly = true)
  public Publication get(UUID workspace, UUID batch) {
    var c = queries.context(batch);
    if (!workspace.equals(c.get("workspace_id")))
      throw new ResourceNotFoundException("Batch was not found in this workspace.");
    authz.require(authz.canWorkspace(workspace, "WORKSPACE:trace.publish"));
    return view(
        publications
            .findByBatchId(batch)
            .orElseThrow(() -> new ResourceNotFoundException("Trace publication was not found.")));
  }

  private Map<String, Object> lock(UUID workspace, UUID batch) {
    return lock(workspace, batch, true);
  }

  private Map<String, Object> lock(UUID workspace, UUID batch, boolean requireReceived) {
    var c = queries.context(batch);
    if (!workspace.equals(c.get("workspace_id")))
      throw new ResourceNotFoundException("Batch was not found in this workspace.");
    queries.lockPublicationContext(c, authz.company().companyId());
    authz.require(authz.canWorkspace(workspace, "WORKSPACE:trace.publish"));
    if (c.get("received_at") == null)
      throw new BusinessRuleException("Receive the batch before publishing a trace.");
    if (requireReceived
        && (!"RECEIVED".equals(c.get("status"))
            || ((java.math.BigDecimal) c.get("received_quantity")).signum() <= 0))
      throw new BusinessRuleException(
          "Only received, positive-quantity batches can publish a trace.");
    return c;
  }

  private void changed(UUID workspace, TracePublication p) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        workspace,
        "TRACE_PUBLICATION_CHANGED",
        "TRACE_PUBLICATION",
        p.getId(),
        Map.of("revision", p.getRevisionNumber(), "status", p.getStatus()));
    outbox.enqueue(
        "TRACE_PUBLICATION",
        p.getId(),
        "domain.events",
        "TRACE_PUBLICATION_CHANGED",
        Map.of(
            "publicationId",
            p.getId(),
            "workspaceId",
            workspace,
            "publicToken",
            p.getPublicToken()));
    String token = p.getPublicToken();
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            cache.invalidateBestEffort(token);
          }
        });
  }

  private Publication view(TracePublication p) {
    return new Publication(
        p.getId(),
        p.getBatchId(),
        p.getPublicToken(),
        p.getStatus(),
        p.getRevisionNumber(),
        p.getPublishedAt(),
        publicBaseUrl + p.getPublicToken());
  }
}
