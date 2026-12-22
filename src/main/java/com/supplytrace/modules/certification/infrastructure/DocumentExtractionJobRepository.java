package com.supplytrace.modules.certification.infrastructure;

import com.supplytrace.modules.certification.domain.DocumentExtractionJob;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface DocumentExtractionJobRepository
    extends JpaRepository<DocumentExtractionJob, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from DocumentExtractionJob e where e.id=:id")
  Optional<DocumentExtractionJob> lock(@Param("id") UUID id);

  @Query(
      value =
          "select id from document_extraction_jobs where status in ('PROCESSING','QUEUED') and"
              + " coalesce(started_at,created_at)<:before order by created_at limit 20",
      nativeQuery = true)
  List<UUID> stale(@Param("before") java.time.Instant before);
}
