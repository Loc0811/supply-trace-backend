package com.supplytrace.modules.certification.infrastructure;

import com.supplytrace.modules.certification.domain.Certificate;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface CertificateRepository extends JpaRepository<Certificate, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Certificate e where e.id=:id")
  Optional<Certificate> lock(@Param("id") UUID id);

  Page<Certificate> findByCompanyId(UUID company, Pageable page);
}
