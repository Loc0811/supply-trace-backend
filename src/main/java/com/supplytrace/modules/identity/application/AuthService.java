package com.supplytrace.modules.identity.application;

import com.supplytrace.config.AuthProperties;
import com.supplytrace.modules.identity.api.AuthDtos.*;
import com.supplytrace.modules.identity.domain.*;
import com.supplytrace.modules.identity.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.BusinessRuleException;
import com.supplytrace.shared.exception.EmailNotVerifiedException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  private final UserRepository users;
  private final AuthSessionRepository sessions;
  private final PasswordEncoder passwords;
  private final TokenService tokens;
  private final AuthProperties properties;
  private final AuditLogService audit;
  private final CurrentActorProvider actors;
  private final String dummyHash;
  private final com.supplytrace.modules.realtime.application.ConnectionRevocations revocations;

  public AuthService(
      UserRepository users,
      AuthSessionRepository sessions,
      PasswordEncoder passwords,
      TokenService tokens,
      AuthProperties properties,
      AuditLogService audit,
      CurrentActorProvider actors,
      com.supplytrace.modules.realtime.application.ConnectionRevocations revocations) {
    this.users = users;
    this.sessions = sessions;
    this.passwords = passwords;
    this.tokens = tokens;
    this.properties = properties;
    this.audit = audit;
    this.actors = actors;
    this.revocations = revocations;
    this.dummyHash = passwords.encode(UUID.randomUUID().toString());
  }

  @Transactional
  public Tokens login(Login input) {
    var found = users.lockByEmail(input.email());
    boolean matches =
        input.password().getBytes(StandardCharsets.UTF_8).length <= 72
            && passwords.matches(
                input.password(), found.map(User::getPasswordHash).orElse(dummyHash));
    if (!matches || found.isEmpty()) throw invalid();
    User user = users.lockById(found.get().getId()).orElseThrow(AuthService::invalid);
    if (user.getStatus() != UserStatus.ACTIVE) throw invalid();
    if (properties.requireEmailVerification() && user.getEmailVerifiedAt() == null)
      throw new EmailNotVerifiedException();
    Tokens result = issue(user, UUID.randomUUID());
    audit.record(user.getId(), null, null, "LOGIN", "USER", user.getId(), Map.of());
    return result;
  }

  // The rejection must commit the family revocation and audit, not roll them back.
  @Transactional(noRollbackFor = BadCredentialsException.class)
  public Tokens refresh(Refresh input) {
    String hash = tokens.hash(input.refreshToken());
    UUID userId = sessions.ownerOfHash(hash).orElseThrow(AuthService::invalid);
    User user = users.lockById(userId).orElseThrow(AuthService::invalid);
    AuthSession old = sessions.lockByHash(hash).orElseThrow(AuthService::invalid);
    if (old.getRevokedAt() != null || old.getReplacedBySessionId() != null) {
      sessions.revokeFamily(old.getFamilyId());
      revocations.user(userId);
      audit.record(
          userId, null, null, "REFRESH_REUSE_DETECTED", "AUTH_SESSION", old.getId(), Map.of());
      throw invalid();
    }
    if (user.getStatus() != UserStatus.ACTIVE || !old.getExpiresAt().isAfter(Instant.now()))
      throw invalid();
    String raw = tokens.randomRefresh();
    AuthSession next =
        sessions.saveAndFlush(
            new AuthSession(
                userId,
                tokens.hash(raw),
                old.getFamilyId(),
                Instant.now().plus(properties.refreshTtl())));
    old.rotateTo(next.getId());
    audit.record(userId, null, null, "SESSION_ROTATED", "AUTH_SESSION", next.getId(), Map.of());
    return new Tokens(
        tokens.access(user, next.getId()), raw, "Bearer", properties.accessTtl().toSeconds());
  }

  @Transactional
  public void changePassword(ChangePassword input) {
    UUID userId = actors.current().userId();
    User user = users.lockById(userId).orElseThrow(AuthService::invalid);
    if (user.getStatus() != UserStatus.ACTIVE) throw invalid();
    String current = input.currentPassword(), next = input.newPassword();
    if (current == null
        || current.getBytes(StandardCharsets.UTF_8).length > 72
        || !passwords.matches(current, user.getPasswordHash()))
      throw new BusinessRuleException("Current password is incorrect.");
    if (next == null
        || next.length() < 12
        || next.length() > 72
        || next.getBytes(StandardCharsets.UTF_8).length > 72)
      throw new BusinessRuleException(
          "Password must be 12–72 characters and at most 72 UTF-8 bytes.");
    if (passwords.matches(next, user.getPasswordHash()))
      throw new BusinessRuleException("New password must differ from the current password.");
    user.changePassword(passwords.encode(next));
    sessions.revokeAllWithReason(userId, "PASSWORD_CHANGED");
    revocations.user(userId);
    audit.record(userId, null, null, "PASSWORD_CHANGED", "USER", userId, Map.of());
  }

  @Transactional
  public void logout(boolean allDevices) {
    var actor = actors.current();
    users.lockById(actor.userId()).orElseThrow(AuthService::invalid);
    if (allDevices) revocations.user(actor.userId());
    else revocations.session(actor.userId(), actor.sessionId());
    if (allDevices) sessions.revokeAll(actor.userId());
    else sessions.findById(actor.sessionId()).orElseThrow(AuthService::invalid).revoke("LOGOUT");
    audit.record(
        actor.userId(),
        null,
        null,
        "LOGOUT",
        "AUTH_SESSION",
        actor.sessionId(),
        Map.of("allDevices", allDevices));
  }

  @Transactional(readOnly = true)
  public UserView me() {
    return IdentityService.view(
        users.findById(actors.current().userId()).orElseThrow(AuthService::invalid));
  }

  private Tokens issue(User user, UUID family) {
    String raw = tokens.randomRefresh();
    var session =
        sessions.saveAndFlush(
            new AuthSession(
                user.getId(),
                tokens.hash(raw),
                family,
                Instant.now().plus(properties.refreshTtl())));
    return new Tokens(
        tokens.access(user, session.getId()), raw, "Bearer", properties.accessTtl().toSeconds());
  }

  private static BadCredentialsException invalid() {
    return new BadCredentialsException("Invalid credentials or session.");
  }
}
