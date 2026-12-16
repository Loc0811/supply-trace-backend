package com.supplytrace.modules.identity.infrastructure;

import com.supplytrace.modules.identity.domain.ActorPrincipal;
import com.supplytrace.shared.web.SecurityProblemWriter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@RequiredArgsConstructor
public class SessionValidationFilter extends OncePerRequestFilter {
  private final AuthSessionRepository sessions;
  private final SecurityProblemWriter errors;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth instanceof JwtAuthenticationToken verified) {
      ActorPrincipal actor;
      try {
        var jwt = verified.getToken();
        UUID user = UUID.fromString(jwt.getSubject());
        UUID session = UUID.fromString(jwt.getClaimAsString("sid"));
        if (!sessions.valid(user, session)) throw new IllegalArgumentException("Inactive session");
        actor = new ActorPrincipal(user, session, jwt.getClaimAsString("email"));
      } catch (IllegalArgumentException | NullPointerException ex) {
        SecurityContextHolder.clearContext();
        errors.write(response, HttpStatus.UNAUTHORIZED);
        return;
      }
      SecurityContextHolder.getContext()
          .setAuthentication(new UsernamePasswordAuthenticationToken(actor, null, List.of()));
    }
    chain.doFilter(request, response);
  }
}
