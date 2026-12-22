package com.supplytrace.modules.transport.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Best-effort live position, published only after durable telemetry metadata commits. */
public record TripLocationUpdated(
    UUID tripId,
    UUID sampleId,
    BigDecimal latitude,
    BigDecimal longitude,
    BigDecimal accuracyMeters,
    Instant occurredAt,
    String areaCode) {}
