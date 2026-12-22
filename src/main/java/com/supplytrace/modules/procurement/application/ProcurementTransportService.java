package com.supplytrace.modules.procurement.application;

import com.supplytrace.modules.procurement.infrastructure.SupplyOrderRepository;
import com.supplytrace.shared.exception.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class ProcurementTransportService {
  private final SupplyOrderRepository orders;

  public record OrderRef(
      UUID id,
      UUID workspaceId,
      UUID productId,
      UUID unitId,
      BigDecimal quantity,
      String shippingResponsibility,
      String status) {}

  @Transactional(propagation = Propagation.MANDATORY)
  public OrderRef lockReferencedOrder(UUID id) {
    var o =
        orders.lock(id).orElseThrow(() -> new ResourceNotFoundException("Order was not found."));
    return new OrderRef(
        id,
        o.getWorkspaceId(),
        o.getWorkspaceProductId(),
        o.getUnitId(),
        o.getRequestedQuantity(),
        o.getShippingResponsibility(),
        o.getStatus());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public OrderRef context(UUID id) {
    var o = orders.findById(id).orElseThrow();
    return new OrderRef(
        id,
        o.getWorkspaceId(),
        o.getWorkspaceProductId(),
        o.getUnitId(),
        o.getRequestedQuantity(),
        o.getShippingResponsibility(),
        o.getStatus());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void complete(UUID id) {
    var o = orders.findById(id).orElseThrow();
    if (!o.getStatus().equals("AWARDED"))
      throw new ConflictException("Only awarded orders can complete through receiving.");
    o.complete();
    orders.flush();
  }
}
