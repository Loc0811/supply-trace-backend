package com.supplytrace.modules.identity.api;

import com.supplytrace.modules.identity.api.AuthDtos.*;
import com.supplytrace.modules.identity.application.IdentityService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Identity")
@RequiredArgsConstructor
public class AuthController {
  private final com.supplytrace.modules.access.application.ActorProfileService profiles;
  private final IdentityService identity;
  private final com.supplytrace.modules.identity.application.AuthService auth;
  private final com.supplytrace.modules.identity.application.AccountTokenService accountTokens;

  @PostMapping("/verify-email/request")
  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  @ResponseStatus(HttpStatus.ACCEPTED)
  public void requestVerification(@Valid @RequestBody EmailRequest input) {
    accountTokens.requestVerification(input.email());
  }

  @PostMapping("/verify-email/preview")
  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  public TokenPreview previewVerification(@Valid @RequestBody AccountToken input) {
    return new TokenPreview(accountTokens.previewVerification(input.token()));
  }

  @PostMapping("/verify-email/confirm")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void confirmVerification(@Valid @RequestBody AccountToken input) {
    accountTokens.confirmVerification(input.token());
  }

  @PostMapping("/password-reset/request")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public void requestReset(@Valid @RequestBody PasswordResetRequest input) {
    accountTokens.requestReset(input.email());
  }

  @PostMapping("/password-reset/preview")
  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  public TokenPreview previewReset(@Valid @RequestBody AccountToken input) {
    return new TokenPreview(accountTokens.previewReset(input.token()));
  }

  @PostMapping("/password-reset/confirm")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void confirmReset(@Valid @RequestBody PasswordResetConfirm input) {
    accountTokens.confirmReset(input.token(), input.newPassword());
  }

  @PostMapping("/change-password")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void changePassword(@Valid @RequestBody ChangePassword input) {
    auth.changePassword(input);
  }

  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public UserView register(@Valid @RequestBody Register input) {
    return identity.register(input);
  }

  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  @PostMapping("/login")
  public Tokens login(@Valid @RequestBody Login input) {
    return auth.login(input);
  }

  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  @PostMapping("/refresh")
  public Tokens refresh(@Valid @RequestBody Refresh input) {
    return auth.refresh(input);
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void logout(@RequestBody(required = false) Logout input) {
    auth.logout(input != null && input.allDevices());
  }

  @GetMapping("/me")
  public java.util.Map<String, Object> me() {
    var result = profiles.context();
    result.put("user", auth.me());
    return result;
  }

  @PatchMapping("/me")
  @PreAuthorize("isAuthenticated()")
  public UserView updateProfile(@Valid @RequestBody UpdateProfile input) {
    return auth.updateProfile(input);
  }
}
