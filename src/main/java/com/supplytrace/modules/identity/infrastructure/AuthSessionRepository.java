package com.supplytrace.modules.identity.infrastructure;

import com.supplytrace.modules.identity.domain.AuthSession;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {
  @Query(
      value = "select user_id from auth_sessions where refresh_token_hash=:hash",
      nativeQuery = true)
  Optional<UUID> ownerOfHash(@Param("hash") String hash);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from AuthSession s where s.refreshTokenHash=:hash")
  Optional<AuthSession> lockByHash(@Param("hash") String hash);

  @Query(
      value =
          "select exists(select 1 from auth_sessions s join users u on u.id=s.user_id where"
              + " s.id=:session and s.user_id=:user and s.revoked_at is null and"
              + " s.expires_at>current_timestamp and u.status='ACTIVE')",
      nativeQuery = true)
  boolean valid(@Param("user") UUID user, @Param("session") UUID session);

  @Modifying
  @Query(
      value =
          "update auth_sessions set revoked_at=current_timestamp,revocation_reason='REUSE_DETECTED'"
              + " where family_id=:family and revoked_at is null",
      nativeQuery = true)
  int revokeFamily(@Param("family") UUID family);

  @Modifying
  @Query(
      value =
          "update auth_sessions set revoked_at=current_timestamp,revocation_reason='LOGOUT' where"
              + " user_id=:user and revoked_at is null",
      nativeQuery = true)
  int revokeAll(@Param("user") UUID user);

  @Modifying
  @Query(
      value =
          "update auth_sessions set revoked_at=current_timestamp,revocation_reason=:reason where"
              + " user_id=:user and revoked_at is null",
      nativeQuery = true)
  int revokeAllWithReason(@Param("user") UUID user, @Param("reason") String reason);
}
