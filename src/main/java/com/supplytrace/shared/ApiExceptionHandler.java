package com.supplytrace.shared;

import com.supplytrace.shared.exception.EmailNotVerifiedException;
import com.supplytrace.shared.exception.TooManyRequestsException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler({
    org.springframework.dao.QueryTimeoutException.class,
    org.springframework.transaction.TransactionTimedOutException.class
  })
  ProblemDetail queryTimeout(Exception ex) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.SERVICE_UNAVAILABLE, "Query timed out. Narrow your filters and retry.");
  }

  @ExceptionHandler({
    org.springframework.data.core.PropertyReferenceException.class,
    org.springframework.dao.InvalidDataAccessApiUsageException.class
  })
  ProblemDetail invalidQuery(Exception ex) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.BAD_REQUEST, "Invalid query or sort parameter.");
  }

  @ExceptionHandler(org.springframework.web.bind.ServletRequestBindingException.class)
  ProblemDetail invalidBinding(Exception ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request parameter.");
  }

  @ExceptionHandler(EmailNotVerifiedException.class)
  ProblemDetail emailNotVerified(EmailNotVerifiedException ex) {
    var problem = domain(ex);
    problem.setProperty("code", "EMAIL_NOT_VERIFIED");
    return problem;
  }

  @ExceptionHandler(TooManyRequestsException.class)
  ResponseEntity<ProblemDetail> emailCooldown(TooManyRequestsException ex) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, Long.toString(ex.retryAfterSeconds()))
        .body(domain(ex));
  }

  @ExceptionHandler(com.supplytrace.shared.exception.DomainException.class)
  ProblemDetail domain(com.supplytrace.shared.exception.DomainException ex) {
    var problem = ProblemDetail.forStatusAndDetail(ex.status(), ex.getMessage());
    String id = org.slf4j.MDC.get("correlationId");
    if (id != null) problem.setProperty("correlationId", id);
    return problem;
  }

  @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
  ProblemDetail denied(Exception ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access is denied.");
  }

  @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
  ProblemDetail unauthorized(Exception ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication is required.");
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail invalidDto(MethodArgumentNotValidException ex) {
    var problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed.");
    problem.setProperty(
        "errors",
        ex.getBindingResult().getFieldErrors().stream()
            .map(
                e ->
                    java.util.Map.of(
                        "field",
                        e.getField(),
                        "message",
                        e.getDefaultMessage() == null ? "Invalid value" : e.getDefaultMessage()))
            .toList());
    return problem;
  }

  @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class})
  ProblemDetail malformedRequest(Exception ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request content.");
  }

  @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
  ProblemDetail integrity(Exception ex) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.CONFLICT, "The operation conflicts with existing data.");
  }

  @ExceptionHandler(
      org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
  ProblemDetail invalidParameter(Exception ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request parameter.");
  }

  @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
  ProblemDetail missingEndpoint(Exception ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Resource was not found.");
  }

  @ExceptionHandler({
    org.springframework.dao.PessimisticLockingFailureException.class,
    org.springframework.dao.OptimisticLockingFailureException.class
  })
  ProblemDetail concurrentChange(Exception ex) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.CONFLICT, "Concurrent data change; retry the request.");
  }
}
