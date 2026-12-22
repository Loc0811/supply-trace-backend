package com.supplytrace.shared.security;

import com.supplytrace.modules.identity.domain.ActorPrincipal;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

public final class ActorExecution {
  private ActorExecution() {}

  public static <T> T as(ActorPrincipal actor, Supplier<T> action) {
    var previous = SecurityContextHolder.getContext();
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new UsernamePasswordAuthenticationToken(actor, null, List.of()));
    try {
      SecurityContextHolder.setContext(context);
      return action.get();
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }
}
