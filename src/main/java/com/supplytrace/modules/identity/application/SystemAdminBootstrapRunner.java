package com.supplytrace.modules.identity.application;

import com.supplytrace.config.AuthProperties;
import com.supplytrace.modules.access.application.AdminRoleService;
import com.supplytrace.modules.identity.domain.User;
import com.supplytrace.modules.identity.infrastructure.UserRepository;
import com.supplytrace.shared.audit.AuditLogService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SystemAdminBootstrapRunner implements ApplicationRunner {
  private final AuthProperties properties;
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final AdminRoleService roles;
  private final AuditLogService audit;

  @Override
  @Transactional
  public void run(ApplicationArguments arguments) {
    String email = properties.bootstrapAdminEmail(), password = properties.bootstrapAdminPassword();
    if ((email == null || email.isBlank()) && (password == null || password.isBlank())) return;
    if (email == null
        || email.isBlank()
        || password == null
        || password.length() < 12
        || password.getBytes(StandardCharsets.UTF_8).length > 72)
      throw new IllegalStateException(
          "Configure both bootstrap email and a password of 12 characters to 72 UTF-8 bytes.");
    email = email.trim().toLowerCase(Locale.ROOT);
    if (users.byEmail(email).isPresent()) return;
    User user = new User(email, passwords.encode(password), "System Administrator");
    user.verifyEmail(Instant.now());
    user = users.saveAndFlush(user);
    roles.grantToNewUser(user.getId());
    audit.record(user.getId(), null, null, "ADMIN_BOOTSTRAPPED", "USER", user.getId(), Map.of());
  }
}
