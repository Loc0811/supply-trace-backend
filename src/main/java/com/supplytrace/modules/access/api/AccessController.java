package com.supplytrace.modules.access.api;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/access")
@Tag(name = "Access")
@RequiredArgsConstructor
public class AccessController {
  private final com.supplytrace.modules.access.application.PermissionCatalogService catalog;

  @GetMapping("/permissions")
  @PreAuthorize("isAuthenticated()")
  public List<Map<String, Object>> permissions() {
    return catalog.list();
  }
}
