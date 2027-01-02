package com.supplytrace.modules.trace.api;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class TraceDtos {
  private TraceDtos() {}

  public record Product(
      String nameAtPublication,
      String code,
      JsonNode specification,
      String unitCode,
      String unitName) {}

  public record Cycle(String name, String productionType, LocalDate startedOn, LocalDate endedOn) {}

  public record Journal(String activityName, Instant occurredAt, JsonNode data) {}

  public record Certificate(
      UUID certificateId,
      UUID companyId,
      String scope,
      String name,
      String number,
      String issuer,
      String scopeDescription,
      LocalDate validFrom,
      LocalDate validUntil,
      boolean revokedAtPublication,
      boolean revokedNow) {}

  public record Milestone(String eventType, String areaNameSnapshot, Instant occurredAt) {}

  public record Receipt(Instant receivedAt, BigDecimal receivedQuantity, String unitCode) {}

  public record History(
      int schemaVersion,
      String batchCode,
      UUID supplierCompanyId,
      UUID carrierCompanyId,
      UUID distributorCompanyId,
      UUID workspaceId,
      UUID supplierProductId,
      UUID workspaceProductId,
      Product product,
      Cycle productionCycle,
      List<Journal> journals,
      List<Certificate> certificates,
      List<Certificate> companyCertificates,
      List<Milestone> transportation,
      Receipt receipt) {}

  public record Names(
      String supplierCompanyName,
      String carrierCompanyName,
      String distributorCompanyName,
      String workspaceName,
      String supplierProductName,
      String workspaceProductName,
      boolean hasProductImage) {}

  public record PublicView(
      String token, int revisionNumber, Instant publishedAt, Names names, History history) {}

  public record Publication(
      UUID id,
      UUID batchId,
      String publicToken,
      String status,
      int revisionNumber,
      Instant publishedAt,
      String publicUrl) {}
}
