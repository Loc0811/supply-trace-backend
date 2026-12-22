package com.supplytrace.modules.identity.domain;

import java.util.UUID;

public record ActorPrincipal(UUID userId, UUID sessionId, String email)
    implements java.security.Principal {
  @Override
  public String getName() {
    return userId.toString();
  }
}
