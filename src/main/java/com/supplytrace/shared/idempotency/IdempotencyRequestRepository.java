package com.supplytrace.shared.idempotency;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface IdempotencyRequestRepository extends JpaRepository<IdempotencyRequest, UUID> {
  Optional<IdempotencyRequest> findByUserIdAndOperationAndIdempotencyKey(
      UUID userId, String operation, String idempotencyKey);

  @Query(value = "select pg_try_advisory_xact_lock(hashtextextended(:key,0))", nativeQuery = true)
  boolean tryLock(@Param("key") String key);
}
