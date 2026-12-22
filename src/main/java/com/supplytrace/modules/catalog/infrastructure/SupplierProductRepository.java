package com.supplytrace.modules.catalog.infrastructure;

import com.supplytrace.modules.catalog.domain.SupplierProduct;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplierProductRepository extends JpaRepository<SupplierProduct, UUID> {
  Page<SupplierProduct> findByCompanyId(UUID companyId, Pageable page);

  Optional<SupplierProduct> findByIdAndCompanyId(UUID id, UUID companyId);
}
