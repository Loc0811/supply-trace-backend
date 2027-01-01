package com.supplytrace.modules.admin.api;

import java.time.Instant;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class AdminDtos {
  private AdminDtos() {}

  public record CompanyView(
      UUID id,
      String name,
      String taxCode,
      UUID ownerUserId,
      String ownerEmail,
      String ownerFullName,
      String status,
      Instant createdAt) {}

  public record UserView(
      UUID id,
      String email,
      String fullName,
      String status,
      Instant emailVerifiedAt,
      UUID companyId,
      String companyName,
      List<String> systemRoles,
      Instant createdAt) {}

  public record AuditFilter(
      UUID companyId,
      UUID workspaceId,
      UUID actorUserId,
      String action,
      String entityType,
      UUID entityId,
      Instant from,
      Instant to) {}

  public record AuditView(
      UUID id,
      UUID actorUserId,
      UUID companyId,
      UUID workspaceId,
      String action,
      String entityType,
      UUID entityId,
      JsonNode details,
      String correlationId,
      Instant occurredAt) {}
}
