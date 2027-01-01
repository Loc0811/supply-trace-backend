package com.supplytrace.modules.identity.api;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public final class AuthDtos {
  private AuthDtos() {}

  public record Register(
      @NotBlank @Email @Size(max = 254) String email,
      @NotBlank @Size(min = 12, max = 72) String password,
      @NotBlank @Size(max = 200) String fullName) {
    public Register {
      if (email != null) email = email.trim().toLowerCase(Locale.ROOT);
      if (fullName != null) fullName = fullName.trim();
    }
  }

  public record Login(
      @NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {
    public Login {
      if (email != null) email = email.trim().toLowerCase(Locale.ROOT);
    }
  }

  public record Refresh(@NotBlank @Size(max = 200) String refreshToken) {}

  public record Logout(boolean allDevices) {}

  public record UserView(
      UUID id, String email, String fullName, String status, Instant emailVerifiedAt) {}

  public record AccountToken(@NotBlank @Size(max = 200) String token) {}

  public record PasswordResetRequest(@NotBlank @Email @Size(max = 254) String email) {}

  public record PasswordResetConfirm(
      @NotBlank @Size(max = 200) String token,
      @NotBlank @Size(min = 12, max = 72) String newPassword) {}

  public record Tokens(String accessToken, String refreshToken, String tokenType, long expiresIn) {}
}
