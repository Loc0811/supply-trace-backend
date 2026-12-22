package com.supplytrace.modules.transport.api;

import com.supplytrace.modules.transport.api.GpsDtos.*;
import com.supplytrace.modules.transport.api.TripDtos.*;
import com.supplytrace.modules.transport.application.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.*;

@RestController
@RequestMapping("/api/v1/trips/{tripId}")
@Tag(name = "Transport Execution")
@RequiredArgsConstructor
public class TripExecutionController {
  private final TripDispatchService dispatch;
  private final TripExecutionService execution;
  private final ObjectMapper json;

  @PostMapping("/assignments")
  @PreAuthorize("@tripAccess.canDispatchTrip(#tripId)")
  public TripDispatchService.View assign(
      @PathVariable UUID tripId, @Valid @RequestBody Assignment in) {
    return dispatch.assign(tripId, in);
  }

  @GetMapping("/assignments")
  @PreAuthorize("@tripAccess.canViewTripAsParticipant(#tripId)")
  public List<TripDispatchService.View> assignments(@PathVariable UUID tripId) {
    return dispatch.history(tripId);
  }

  @PostMapping("/start")
  @PreAuthorize("@tripAccess.canStartTrip(#tripId)")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void start(@PathVariable UUID tripId, @Valid @RequestBody(required = false) Start in) {
    execution.start(tripId, in == null ? new Start(null, null) : in);
  }

  @PostMapping("/stops/{stopId}/arrive")
  @PreAuthorize("@tripAccess.canDriveTrip(#tripId)")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void arrive(@PathVariable UUID tripId, @PathVariable UUID stopId) {
    execution.arrive(tripId, stopId);
  }

  @PostMapping("/gps")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @PreAuthorize("@tripAccess.canDriveTrip(#tripId)")
  public Accepted gps(@PathVariable UUID tripId, @RequestBody JsonNode payload) {
    try {
      if (payload == null || !payload.isObject() && !payload.isArray())
        throw new com.supplytrace.shared.exception.BusinessRuleException(
            "GPS must be an object or array.");
      List<Sample> samples = new ArrayList<>();
      if (payload.isArray()) {
        if (payload.size() > 50)
          throw new com.supplytrace.shared.exception.BusinessRuleException(
              "GPS batch exceeds 50 samples.");
        for (var n : payload) samples.add(json.treeToValue(n, Sample.class));
      } else samples.add(json.treeToValue(payload, Sample.class));
      return execution.gps(tripId, samples);
    } catch (tools.jackson.core.JacksonException ex) {
      throw new com.supplytrace.shared.exception.BusinessRuleException("Malformed GPS sample.");
    }
  }
}
