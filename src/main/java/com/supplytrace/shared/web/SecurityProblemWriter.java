package com.supplytrace.shared.web;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class SecurityProblemWriter {
  private final ObjectMapper json;

  public void write(HttpServletResponse response, HttpStatus status) throws IOException {
    response.setStatus(status.value());
    response.setContentType("application/problem+json");
    var problem =
        ProblemDetail.forStatusAndDetail(
            status,
            status == HttpStatus.UNAUTHORIZED
                ? "Authentication is required."
                : "Access is denied.");
    if (MDC.get("correlationId") != null)
      problem.setProperty("correlationId", MDC.get("correlationId"));
    if (status == HttpStatus.UNAUTHORIZED) response.setHeader("WWW-Authenticate", "Bearer");
    json.writeValue(response.getOutputStream(), problem);
  }
}
