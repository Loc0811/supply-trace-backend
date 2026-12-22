package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.transport.infrastructure.GpsCache;
import com.supplytrace.shared.exception.ResourceNotFoundException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class TripPositionService {
  private final GpsCache cache;

  public JsonNode latest(UUID trip) {
    var value = cache.latest(trip);
    if (value == null) throw new ResourceNotFoundException("Trip has no current cached position.");
    return value;
  }
}
