package com.supplytrace.modules.identity.application;

import com.supplytrace.modules.identity.api.AuthDtos.*;
import com.supplytrace.modules.identity.domain.*;
import com.supplytrace.modules.identity.infrastructure.UserRepository;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class IdentityService {
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final AuditLogService audit;
  private final AccountTokenService accountTokens;

  @Transactional
  public UserView register(Register input) {
    if (input.password().getBytes(StandardCharsets.UTF_8).length > 72)
      throw new BusinessRuleException("Password must be at most 72 UTF-8 bytes.");
    if (users.byEmail(input.email()).isPresent())
      throw new ConflictException("Email is already registered.");
    User user;
    try {
      user =
          users.saveAndFlush(
              new User(input.email(), passwords.encode(input.password()), input.fullName()));
    } catch (DataIntegrityViolationException ex) {
      throw new ConflictException("Email is already registered.");
    }
    audit.record(user.getId(), null, null, "USER_REGISTERED", "USER", user.getId(), Map.of());
    accountTokens.issueVerificationForNewUser(user);
    return view(user);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void lockActiveUser(UUID id) {
    var user =
        users.lockById(id).orElseThrow(() -> new ResourceNotFoundException("User was not found."));
    if (user.getStatus() != UserStatus.ACTIVE)
      throw new BadCredentialsException("Account is unavailable.");
  }

  public static UserView view(User user) {
    return view(user, null);
  }

  public static UserView view(User user, String avatarUrl) {
    return new UserView(
        user.getId(),
        user.getEmail(),
        user.getFullName(),
        user.getStatus().name(),
        user.getEmailVerifiedAt(),
        user.getPhone(),
        user.getGender() == null ? null : user.getGender().name(),
        user.getAvatarFileId(),
        avatarUrl);
  }
}
