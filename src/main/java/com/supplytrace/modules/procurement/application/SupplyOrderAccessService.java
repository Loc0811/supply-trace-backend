package com.supplytrace.modules.procurement.application;

import com.supplytrace.modules.procurement.domain.SupplyOrder;
import com.supplytrace.modules.procurement.infrastructure.*;
import com.supplytrace.shared.exception.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/**
 * All S3/S4 commands: Companies (sorted, SHARE) -> Workspace (SHARE) -> Order -> child rows.
 * Resolve participant/workspace IDs with scalar queries before acquiring locks; never add a new
 * company lock after Workspace/Order. Multi-order workflows must also sort order UUIDs.
 */
@Service
@RequiredArgsConstructor
public class SupplyOrderAccessService {
  private final com.supplytrace.modules.access.application.AuthorizationService authz;
  private final SupplyOrderRepository orders;
  private final ProcurementOperationsRepository operations;

  @Transactional(propagation = Propagation.MANDATORY)
  public SupplyOrder lock(UUID workspace, UUID id) {
    return lock(workspace, id, null);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public SupplyOrder lock(UUID workspace, UUID id, UUID supplierCompany) {
    var companies = new TreeSet<UUID>();
    companies.add(authz.company().companyId());
    if (supplierCompany != null) companies.add(supplierCompany);
    companies.forEach(operations::lockCompany);
    operations.activeWorkspace(workspace);
    var order =
        orders
            .lock(id)
            .filter(o -> o.getWorkspaceId().equals(workspace))
            .orElseThrow(this::missing);
    return order;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public BatchOrder lockForBatch(UUID id) {
    UUID workspace = orders.workspaceId(id).orElseThrow(this::missing);
    var o = lock(workspace, id);
    if (!o.getStatus().equals("AWARDED"))
      throw new BusinessRuleException("Order must have an active award.");
    return new BatchOrder(o.getId(), o.getWorkspaceId(), o.getRequestedQuantity(), o.getUnitId());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Instant databaseNow() {
    return operations.now();
  }

  @Transactional(readOnly = true)
  public SupplyOrder readVisible(UUID workspace, UUID id) {
    if (!authz.canWorkspace(workspace, "WORKSPACE:order.manage")
        && !orders.supplierCanSee(workspace, id, authz.company().companyId())) throw missing();
    return orders.findByIdAndWorkspaceId(id, workspace).orElseThrow(this::missing);
  }

  public record BatchOrder(UUID id, UUID workspaceId, BigDecimal requestedQuantity, UUID unitId) {}

  private ResourceNotFoundException missing() {
    return new ResourceNotFoundException("Supply order was not found in this workspace.");
  }
}
