package com.supplytrace.modules.catalog.application;

import com.supplytrace.modules.catalog.domain.CatalogStatus;
import com.supplytrace.modules.catalog.infrastructure.*;
import com.supplytrace.shared.exception.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogQueryService {
  private final SupplierProductRepository suppliers;
  private final CatalogService catalog;

  public record SupplierRef(UUID id, UUID companyId, String name) {}

  public SupplierRef requireSupplierProduct(UUID id, UUID company) {
    var p =
        suppliers
            .findByIdAndCompanyId(id, company)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Supplier product was not found in this company."));
    if (p.getStatus() != CatalogStatus.ACTIVE)
      throw new BusinessRuleException("Supplier product is inactive.");
    return new SupplierRef(p.getId(), p.getCompanyId(), p.getName());
  }

  public void requireLocation(UUID id, UUID company) {
    catalog.requireLocation(id, company);
  }
}
