package com.supplytrace.modules.identity.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "auth_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthSession {
  @Id private UUID id;
  private UUID userId;
  private String refreshTokenHash;
  private UUID familyId;
  private UUID replacedBySessionId;
  private Instant createdAt;
  private Instant expiresAt;
  private Instant revokedAt;
  private String revocationReason;

  public AuthSession(UUID user, String hash, UUID family, Instant expires) {
    id = UUID.randomUUID();
    userId = user;
    refreshTokenHash = hash;
    familyId = family;
    createdAt = Instant.now();
    expiresAt = expires;
  }

  public void rotateTo(UUID replacement) {
    replacedBySessionId = replacement;
    revoke("ROTATED");
  }

  public void revoke(String reason) {
    if (revokedAt == null) {
      revokedAt = Instant.now();
      revocationReason = reason;
    }
  }
}
