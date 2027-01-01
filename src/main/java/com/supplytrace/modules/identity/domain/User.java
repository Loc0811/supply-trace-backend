package com.supplytrace.modules.identity.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
  @Id private UUID id;
  private String email;
  private String passwordHash;
  private String fullName;

  @Enumerated(EnumType.STRING)
  private UserStatus status;

  private Instant emailVerifiedAt;
  private Instant createdAt;
  private Instant updatedAt;
  @Version private Long version;

  public void verifyEmail(Instant verifiedAt) {
    if (emailVerifiedAt == null) emailVerifiedAt = verifiedAt;
    updatedAt = verifiedAt;
  }

  public void changePassword(String hash) {
    passwordHash = hash;
    updatedAt = Instant.now();
  }

  public User(String email, String hash, String fullName) {
    id = UUID.randomUUID();
    this.email = email;
    passwordHash = hash;
    this.fullName = fullName;
    status = UserStatus.ACTIVE;
    createdAt = Instant.now();
    updatedAt = createdAt;
  }
}
