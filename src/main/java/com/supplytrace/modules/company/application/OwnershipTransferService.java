package com.supplytrace.modules.company.application;

import com.supplytrace.modules.company.api.OwnershipTransferDtos.*;
import com.supplytrace.modules.company.infrastructure.OwnershipTransferRepository;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.realtime.application.ConnectionRevocations;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OwnershipTransferService {
  private final OwnershipTransferRepository repository;
  private final CurrentActorProvider actors;
  private final ConnectionRevocations revocations;
  private final AuditLogService audit;
  private final OutboxService outbox;

  @Transactional(readOnly = true, timeout = 5)
  public List<View> list(UUID company) {
    return repository.list(company);
  }

  @Transactional
  public View create(UUID company, Create input) {
    var c = repository.lockCompany(company);
    UUID actor = actors.current().userId();
    require(c.owner().equals(actor));
    active(c.status());
    if (actor.equals(input.toUserId())) throw new BusinessRuleException("Choose another employee.");
    var now = repository.now();
    repository.expire(company, now);
    if (repository.pending(company))
      throw new ConflictException("An ownership transfer is already pending.");
    repository.activeMember(company, input.toUserId());
    UUID id =
        repository.create(company, actor, input.toUserId(), now, now.plus(Duration.ofHours(72)));
    audit.record(
        actor,
        company,
        null,
        "COMPANY_OWNERSHIP_TRANSFER_REQUESTED",
        "OWNERSHIP_TRANSFER",
        id,
        Map.of("toUserId", input.toUserId()));
    outbox.enqueue(
        "COMPANY",
        company,
        "domain.events",
        "COMPANY_OWNERSHIP_TRANSFER_REQUESTED",
        Map.of("companyId", company, "transferId", id, "fromUserId", actor, "toUserId", input.toUserId()));
    return repository.list(company).stream()
        .filter(v -> v.id().equals(id))
        .findFirst()
        .orElseThrow();
  }

  @Transactional(noRollbackFor = ExpiredTransferException.class)
  public void resolve(UUID company, UUID id, String decision) {
    var c = repository.lockCompany(company);
    var r = repository.lock(company, id);
    UUID actor = actors.current().userId();
    require((decision.equals("CANCELLED") ? r.from() : r.to()).equals(actor));
    if (!r.status().equals("PENDING"))
      throw new ConflictException("Ownership transfer is no longer pending.");
    var now = repository.now();
    if (!now.isBefore(r.expiresAt())) {
      repository.resolve(id, "EXPIRED", now);
      throw new ExpiredTransferException();
    }
    if (decision.equals("ACCEPTED")) {
      active(c.status());
      if (!c.owner().equals(r.from()))
        throw new ConflictException("Company ownership has changed.");
      UUID member = repository.activeMember(company, r.to());
      repository.transfer(company, r.from(), r.to(), member, actor);
      repository.resolve(id, decision, now);
      revocations.changed();
      audit.record(
          actor,
          company,
          null,
          "COMPANY_OWNERSHIP_TRANSFERRED",
          "COMPANY",
          company,
          Map.of("transferId", id, "fromUserId", r.from(), "toUserId", r.to()));
      outbox.enqueue(
          "COMPANY",
          company,
          "domain.events",
          "COMPANY_OWNERSHIP_TRANSFERRED",
          Map.of("companyId", company, "fromUserId", r.from(), "toUserId", r.to()));
    } else {
      repository.resolve(id, decision, now);
      String event = "COMPANY_OWNERSHIP_TRANSFER_" + decision;
      audit.record(actor, company, null, event, "OWNERSHIP_TRANSFER", id, Map.of());
      outbox.enqueue(
          "COMPANY",
          company,
          "domain.events",
          event,
          Map.of("companyId", company, "transferId", id, "fromUserId", r.from(), "toUserId", r.to()));
    }
  }

  private void require(boolean condition) {
    if (!condition) throw new AccessDeniedException("Access is denied.");
  }

  private void active(String status) {
    if (!status.equals("ACTIVE")) throw new BusinessRuleException("Company must be active.");
  }

  public static class ExpiredTransferException extends ConflictException {
    public ExpiredTransferException() {
      super("Ownership transfer has expired.");
    }
  }
}
