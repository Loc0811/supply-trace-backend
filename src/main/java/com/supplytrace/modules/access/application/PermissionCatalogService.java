package com.supplytrace.modules.access.application;

import com.supplytrace.modules.access.infrastructure.AccessQueryRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, timeout = 5)
@RequiredArgsConstructor
public class PermissionCatalogService {
  private final AccessQueryRepository queries;

  public void requireValid(String code, String scope) {
    if (!queries.validPermission(code, scope))
      throw new com.supplytrace.shared.exception.BusinessRuleException(
          "Unknown or inactive permission in this scope.");
  }

  public List<Map<String, Object>> list() {
    return queries.permissionCatalog();
  }
}
