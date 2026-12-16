package com.supplytrace.shared.audit;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class AuditLogService {
  private final AuditLogRepository repository;
  private final ObjectMapper json;

  @Transactional(propagation = Propagation.MANDATORY)
  public void record(
      UUID actor,
      UUID company,
      UUID workspace,
      String action,
      String type,
      UUID entity,
      Map<String, ?> details) {
    repository.save(
        new AuditLog(
            actor,
            company,
            workspace,
            action,
            type,
            entity,
            json.writeValueAsString(sanitize(details)),
            MDC.get("correlationId")));
  }

  private Object sanitize(Object value) {
    if (value instanceof Map<?, ?> map) {
      Map<String, Object> safe = new LinkedHashMap<>();
      map.forEach(
          (key, item) -> {
            String name = String.valueOf(key);
            String lower = name.toLowerCase(Locale.ROOT);
            if (!lower.contains("password")
                && !lower.contains("token")
                && !lower.contains("secret")) safe.put(name, sanitize(item));
          });
      return safe;
    }
    if (value instanceof Collection<?> list) return list.stream().map(this::sanitize).toList();
    if (value == null
        || value instanceof String
        || value instanceof Number
        || value instanceof Boolean
        || value instanceof UUID) return value;
    return "[unsupported]";
  }
}
