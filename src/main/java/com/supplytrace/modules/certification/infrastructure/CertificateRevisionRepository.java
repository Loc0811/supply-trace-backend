package com.supplytrace.modules.certification.infrastructure;

import com.supplytrace.modules.certification.domain.CertificateRevision;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface CertificateRevisionRepository extends JpaRepository<CertificateRevision, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from CertificateRevision e where e.id=:id")
  Optional<CertificateRevision> lock(@Param("id") UUID id);

  Optional<CertificateRevision> findFirstByCertificateIdOrderByRevisionNumberDesc(UUID cert);

  Optional<CertificateRevision> findByCertificateIdAndPublishedTrue(UUID cert);

  Optional<CertificateRevision> findByIdAndCertificateId(UUID id, UUID cert);
}
