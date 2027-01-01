package com.supplytrace.modules.certification.api;

import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;

public final class CertificateDtos {
  private CertificateDtos() {}

  public record Input(
      @Pattern(regexp = "SUPPLY|TRANSPORT|DISTRIBUTION") String scope,
      @Size(max = 150) String number,
      @NotBlank @Size(max = 250) String name,
      @NotBlank @Size(max = 250) String issuer,
      @NotBlank @Size(max = 10000) String scopeDescription,
      @NotNull LocalDate validFrom,
      LocalDate validUntil,
      @NotNull UUID fileId,
      @NotBlank @Pattern(regexp = "DRAFT|SUBMITTED") String status) {}

  public record Review(@Size(max = 2000) String note) {}

  public record Revoke(@NotBlank @Size(max = 2000) String revocationReason) {}

  public record RevisionView(
      UUID id,
      int revisionNumber,
      String number,
      String name,
      String issuer,
      String scopeDescription,
      LocalDate validFrom,
      LocalDate validUntil,
      UUID fileId,
      String reviewStatus,
      boolean published,
      UUID submittedBy,
      UUID reviewedBy,
      Instant reviewedAt,
      String reviewNote) {}

  public record CertificateView(
      UUID id,
      String scope,
      String status,
      RevisionView latestRevision,
      RevisionView publishedRevision,
      boolean currentlyValid,
      Instant revokedAt,
      String revocationReason) {}
}
