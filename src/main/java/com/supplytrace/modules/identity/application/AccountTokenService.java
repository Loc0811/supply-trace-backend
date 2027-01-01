package com.supplytrace.modules.identity.application;

import com.supplytrace.config.AuthProperties;
import com.supplytrace.modules.identity.domain.*;
import com.supplytrace.modules.identity.infrastructure.*;
import com.supplytrace.modules.realtime.application.ConnectionRevocations;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.ratelimit.RateLimitService;
import java.nio.charset.StandardCharsets;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountTokenService {
  private static final String VERIFY = "EMAIL_VERIFICATION", RESET = "PASSWORD_RESET";
  private final AccountTokenRepository repository;
  private final UserRepository users;
  private final AuthSessionRepository sessions;
  private final TokenService tokens;
  private final AuthProperties properties;
  private final PasswordEncoder passwords;
  private final ConnectionRevocations revocations;
  private final AuditLogService audit;
  private final Environment environment;
  private final AccountEmailService accountEmail;
  private final RateLimitService limits;

  @Transactional
  public void requestVerification(String email) {
    String normalized = normalize(email);
    requireCooldown(VERIFY, normalized);
    var user = users.lockByEmail(normalized);
    if (user.isPresent()
        && user.get().getStatus() == UserStatus.ACTIVE
        && user.get().getEmailVerifiedAt() == null)
      issue(user.get(), VERIFY, 24 * 60 * 60, false);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void issueVerificationForNewUser(User user) {
    issue(user, VERIFY, 24 * 60 * 60, true);
  }

  @Transactional
  public void requestReset(String email) {
    String normalized = normalize(email);
    requireCooldown(RESET, normalized);
    // The same user lock serializes reset, login, refresh and session revocation.
    var user = users.lockByEmail(normalized);
    if (user.isPresent() && user.get().getStatus() == UserStatus.ACTIVE)
      issue(user.get(), RESET, 30 * 60, false);
  }

  @Transactional
  public void confirmVerification(String raw) {
    String hash = tokens.hash(raw);
    UUID id = repository.owner(hash, VERIFY).orElseThrow(AccountTokenService::invalid);
    var user = users.lockById(id).orElseThrow(AccountTokenService::invalid);
    if (user.getStatus() != UserStatus.ACTIVE || !repository.consume(hash, VERIFY)) throw invalid();
    user.verifyEmail(repository.now());
    repository.invalidate(id, VERIFY);
    audit.record(id, null, null, "EMAIL_VERIFIED", "USER", id, Map.of());
  }

  @Transactional(readOnly = true)
  public String previewVerification(String raw) {
    return repository.activeEmail(tokens.hash(raw), VERIFY).orElseThrow(AccountTokenService::invalid);
  }

  @Transactional(readOnly = true)
  public String previewReset(String raw) {
    return repository.activeEmail(tokens.hash(raw), RESET).orElseThrow(AccountTokenService::invalid);
  }

  @Transactional
  public void confirmReset(String raw, String password) {
    if (password == null
        || password.length() < 12
        || password.length() > 72
        || password.getBytes(StandardCharsets.UTF_8).length > 72)
      throw new BusinessRuleException(
          "Password must be 12–72 characters and at most 72 UTF-8 bytes.");
    String hash = tokens.hash(raw);
    UUID id = repository.owner(hash, RESET).orElseThrow(AccountTokenService::invalid);
    var user = users.lockById(id).orElseThrow(AccountTokenService::invalid);
    if (user.getStatus() != UserStatus.ACTIVE || !repository.consume(hash, RESET)) throw invalid();
    user.changePassword(passwords.encode(password));
    repository.invalidate(id, RESET);
    sessions.revokeAllWithReason(id, "PASSWORD_CHANGED");
    revocations.user(id);
    audit.record(id, null, null, "PASSWORD_RESET_COMPLETED", "USER", id, Map.of());
  }

  private String normalize(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }

  private void requireCooldown(String purpose, String email) {
    var decision = limits.checkEmailCooldown(purpose, email);
    if (!decision.allowed()) throw new TooManyRequestsException(decision.retryAfterSeconds());
  }

  private void issue(User user, String purpose, int ttl, boolean markCooldownAfterCommit) {
    UUID userId = user.getId();
    String email = user.getEmail();
    String fullName = user.getFullName();
    String raw = tokens.randomRefresh();
    repository.create(userId, purpose, tokens.hash(raw), ttl);
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            if (markCooldownAfterCommit) limits.markEmailCooldown(purpose, email);
            accountEmail.send(purpose, userId, email, fullName, raw);
            if (properties.devLogAccountTokens()
                && environment.acceptsProfiles(Profiles.of("dev", "local")))
              log.info(
                  "Development account token purpose={} userId={} token={}", purpose, userId, raw);
          }
        });
  }

  private static BusinessRuleException invalid() {
    return new BusinessRuleException("Account token is invalid, expired or already used.");
  }
}
