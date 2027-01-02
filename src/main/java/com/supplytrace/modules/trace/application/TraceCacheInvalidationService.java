package com.supplytrace.modules.trace.application;

import com.supplytrace.modules.trace.infrastructure.*;
import com.supplytrace.shared.events.*;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TraceCacheInvalidationService {
  private final ProcessedEventStore processed;
  private final TraceInvalidationQueries queries;
  private final TracePublicCache cache;
  private static final Set<String> TYPES =
      Set.of(
          "TRACE_PUBLICATION_CHANGED",
          "COMPANY_RENAMED",
          "WORKSPACE_RENAMED",
          "SUPPLIER_PRODUCT_RENAMED",
          "SUPPLIER_PRODUCT_IMAGE_CHANGED",
          "WORKSPACE_PRODUCT_RENAMED",
          "WORKSPACE_PRODUCT_IMAGE_CHANGED",
          "CERTIFICATE_REVOKED");

  @Transactional
  public void handle(DomainEvent event) {
    if (!TYPES.contains(event.type()) || !processed.claim("trace-cache-invalidator", event.id()))
      return;
    for (long offset = 0; ; offset += 100) {
      var tokens = queries.tokens(event, offset);
      for (var token : tokens) cache.invalidate(token);
      if (tokens.size() < 100) break;
    }
  }
}
