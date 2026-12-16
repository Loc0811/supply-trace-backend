package com.supplytrace.modules.identity.application;

import com.supplytrace.modules.identity.domain.ActorPrincipal;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentActorProvider {
  public ActorPrincipal current() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null
        && authentication.isAuthenticated()
        && authentication.getPrincipal() instanceof ActorPrincipal actor) return actor;
    throw new BadCredentialsException("Authentication is required.");
  }
}
