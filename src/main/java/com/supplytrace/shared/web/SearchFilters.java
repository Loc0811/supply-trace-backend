package com.supplytrace.shared.web;

import java.time.Instant;
import java.util.*;

public final class SearchFilters {
  private SearchFilters() {}

  public record Basic(String q, String status) {}

  public record Batch(String q, List<String> status) {}

  public record Trip(String q, String status, String selectionMethod) {}

  public record Cycle(String q, String status, UUID supplierProductId) {}

  public record Certificate(String q, String status, String scope, String sortDir) {}

  public record Order(
      String q,
      String status,
      String selectionMethod,
      String shippingResponsibility,
      Instant deliveryDeadlineFrom,
      Instant deliveryDeadlineTo,
      String sortBy) {}
}
