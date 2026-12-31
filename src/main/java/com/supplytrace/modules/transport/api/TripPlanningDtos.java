package com.supplytrace.modules.transport.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class TripPlanningDtos {
  private TripPlanningDtos() {}

  public record LocationOption(UUID id, String name, String address) {}

  public record PickupOption(UUID companyId, String companyName, List<LocationOption> locations) {}

  public record ReadyBatchOption(
      UUID id, String code, String productCode, String productName,
      BigDecimal preparedQuantity, String unitCode, String shippingResponsibility) {}

  public record DeliveryOption(
      UUID workspaceId, String workspaceName, UUID ownerCompanyId, String ownerCompanyName,
      List<LocationOption> locations, List<ReadyBatchOption> readyBatches) {}
}
