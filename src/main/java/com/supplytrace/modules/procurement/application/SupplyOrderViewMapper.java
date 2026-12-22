package com.supplytrace.modules.procurement.application;

import com.supplytrace.modules.procurement.api.ProcurementDtos.OrderView;
import com.supplytrace.modules.procurement.domain.SupplyOrder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class SupplyOrderViewMapper {
  private final ObjectMapper json;

  public OrderView from(SupplyOrder o) {
    return new OrderView(
        o.getId(),
        o.getWorkspaceId(),
        o.getWorkspaceProductId(),
        o.getCode(),
        o.getSelectionMethod(),
        o.getShippingResponsibility(),
        o.getRequestedQuantity(),
        o.getUnitId(),
        json.readTree(o.getProductSnapshot()),
        o.getBidDeadline(),
        o.getBiddingClosedAt(),
        o.getDeliveryDeadline(),
        o.getStatus(),
        o.getPublishedAt(),
        o.getVersion());
  }
}
