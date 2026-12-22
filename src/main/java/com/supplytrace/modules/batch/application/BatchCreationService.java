package com.supplytrace.modules.batch.application;

import com.supplytrace.modules.batch.domain.Batch;
import com.supplytrace.modules.batch.infrastructure.*;
import com.supplytrace.shared.exception.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** Procurement holds the order lock for creation/cancellation; history reads are read-only. */
@Service
@RequiredArgsConstructor
public class BatchCreationService {
  private final BatchRepository batches;
  private final BatchOperationsRepository operations;

  @Transactional(readOnly = true)
  public Map<UUID, UUID> batchIdsForAwards(Collection<UUID> awards) {
    if (awards.isEmpty()) return Map.of();
    Map<UUID, UUID> ids = new HashMap<>();
    for (var batch : batches.findByAwardIdIn(awards)) ids.put(batch.getAwardId(), batch.getId());
    return ids;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public UUID createForAward(
      UUID order, UUID award, UUID company, UUID product, UUID unit, Instant now) {
    return batches.saveAndFlush(new Batch(order, award, company, product, unit, now)).getId();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public UUID cancelForAward(UUID award, Instant now) {
    UUID id =
        batches
            .idForAward(award)
            .orElseThrow(() -> new ResourceNotFoundException("Award batch was not found."));
    var b = batches.lock(id).orElseThrow();
    if (!Set.of("PREPARING", "READY").contains(b.getStatus()) || operations.allocated(id))
      throw new BusinessRuleException(
          "Batch is already allocated, transported or received; award cannot be revoked.");
    b.cancel(now);
    batches.flush();
    return id;
  }
}
