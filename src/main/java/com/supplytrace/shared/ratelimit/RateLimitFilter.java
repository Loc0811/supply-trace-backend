package com.supplytrace.shared.ratelimit;

import com.supplytrace.config.RateLimitProperties;
import com.supplytrace.modules.identity.domain.ActorPrincipal;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {
  private final RateLimitService limits;
  private final RateLimitProperties properties;
  private final ObjectMapper json;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (!properties.enabled() || request.getMethod().equals("OPTIONS")) {
      chain.doFilter(request, response);
      return;
    }
    String path = request.getRequestURI().substring(request.getContextPath().length());
    String group = null, identity = request.getRemoteAddr();
    RateLimitProperties.Rule rule = null;
    if (path.startsWith("/api/v1/public/trace/")) {
      group = "public-trace";
      rule = properties.publicTrace();
    } else if (request.getMethod().equals("POST")
        && (Set.of(
                    "/api/v1/auth/login",
                    "/api/v1/auth/register",
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/verify-email/request",
                    "/api/v1/auth/verify-email/preview")
                .contains(path)
            || path.startsWith("/api/v1/auth/password-reset/"))) {
      group = "auth";
      rule = properties.auth();
    } else if (request.getMethod().equals("POST") && path.matches("/api/v1/trips/[^/]+/gps/?")) {
      var authentication = SecurityContextHolder.getContext().getAuthentication();
      if (authentication != null && authentication.getPrincipal() instanceof ActorPrincipal actor) {
        group = "gps";
        identity = actor.userId().toString();
        rule = properties.gps();
      }
    }
    if (group == null
        && request.getMethod().equals("GET")
        && (request.getParameterMap().containsKey("q")
            || request.getParameterMap().containsKey("keyword")
            || Set.of(
                    "/api/v1/companies/discover",
                    "/api/v1/workspaces/discover",
                    "/api/v1/admin/audit-logs",
                    "/api/v1/admin/companies",
                    "/api/v1/admin/users")
                .contains(path)
            || path.matches("/api/v1/companies/[^/]+/audit-logs"))) {
      group = "search";
      rule = properties.search();
      var authentication = SecurityContextHolder.getContext().getAuthentication();
      if (authentication != null && authentication.getPrincipal() instanceof ActorPrincipal actor)
        identity = actor.userId().toString();
    }
    if (group != null) {
      var decision = limits.check(group, identity, rule);
      if (!decision.allowed()) {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
        var problem =
            ProblemDetail.forStatusAndDetail(
                HttpStatus.TOO_MANY_REQUESTS,
                "Too many requests. Retry after the indicated delay.");
        json.writeValue(response.getOutputStream(), problem);
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
