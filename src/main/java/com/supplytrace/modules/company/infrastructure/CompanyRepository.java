package com.supplytrace.modules.company.infrastructure;

import com.supplytrace.modules.company.domain.Company;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface CompanyRepository extends JpaRepository<Company, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from Company c where c.id=:id")
  Optional<Company> lockById(@Param("id") UUID id);
}
