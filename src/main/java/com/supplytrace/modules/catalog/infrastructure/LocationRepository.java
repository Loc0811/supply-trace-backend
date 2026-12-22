package com.supplytrace.modules.catalog.infrastructure;

import com.supplytrace.modules.catalog.domain.Location;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LocationRepository extends JpaRepository<Location, UUID> {
  Page<Location> findByCompanyId(UUID companyId, Pageable page);

  Optional<Location> findByIdAndCompanyId(UUID id, UUID companyId);
}
