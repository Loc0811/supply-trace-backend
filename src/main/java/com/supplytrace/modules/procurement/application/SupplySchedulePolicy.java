package com.supplytrace.modules.procurement.application;

import com.supplytrace.shared.exception.BusinessRuleException;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class SupplySchedulePolicy {
  public void open(String method, Instant bid, Instant delivery, Instant now) {
    if ("BIDDING".equals(method) && (bid == null || !bid.isAfter(now)))
      throw new BusinessRuleException("Bid deadline must be in the future using database time.");
    delivery("BIDDING".equals(method) ? bid : null, delivery, now);
  }

  public void delivery(Instant bid, Instant delivery, Instant now) {
    if (delivery != null && !delivery.isAfter(now))
      throw new BusinessRuleException(
          "Provide a future delivery deadline when creating or reopening selection.");
    if (delivery != null && bid != null && !delivery.isAfter(bid))
      throw new BusinessRuleException("Delivery deadline must be later than the bid deadline.");
  }
}
