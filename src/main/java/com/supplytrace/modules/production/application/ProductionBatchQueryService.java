package com.supplytrace.modules.production.application;

import com.supplytrace.modules.production.infrastructure.ProductionCycleRepository;
import com.supplytrace.shared.exception.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class ProductionBatchQueryService {
  private final ProductionCycleRepository cycles;

  @Transactional(propagation = Propagation.MANDATORY)
  public void requireUsableCycle(UUID cycle, UUID company, UUID product) {
    var c =
        cycles
            .lockForReference(cycle)
            .filter(
                x -> x.getCompanyId().equals(company) && x.getSupplierProductId().equals(product))
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Cycle must belong to this supplier and product."));
    if (c.getStatus().equals("CANCELLED"))
      throw new BusinessRuleException("Cancelled production cycle cannot supply a batch.");
  }
}
