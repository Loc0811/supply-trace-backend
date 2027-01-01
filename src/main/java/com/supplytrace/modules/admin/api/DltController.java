package com.supplytrace.modules.admin.api;

import com.supplytrace.modules.admin.api.DltDtos.*;
import com.supplytrace.modules.admin.application.DltManagementService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/dlt")
@PreAuthorize("@authz.canSystem('SYSTEM:audit.view_all')")
@RequiredArgsConstructor
public class DltController {
  private final DltManagementService dlt;

  @GetMapping("/{topic}")
  public List<RecordView> list(
      @PathVariable String topic, @RequestParam(defaultValue = "20") int limit) {
    return dlt.list(topic, limit);
  }

  @PostMapping("/{topic}/replay")
  public ReplayResult replay(@PathVariable String topic, @Valid @RequestBody ReplayRequest input) {
    return dlt.replay(topic, input);
  }
}
