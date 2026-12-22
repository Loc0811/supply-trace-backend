package com.supplytrace.modules.trace.infrastructure;

import com.supplytrace.modules.trace.domain.TracePublication;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TracePublicationRepository extends JpaRepository<TracePublication, UUID> {
  Optional<TracePublication> findByBatchId(UUID batch);
}
