package com.supplytrace.shared.exception;

import org.springframework.http.HttpStatus;

/** Only messages deliberately safe for the API belong in domain exceptions. */
public class DomainException extends RuntimeException {
  private final HttpStatus status;

  public DomainException(HttpStatus status, String publicMessage) {
    super(publicMessage);
    this.status = status;
  }

  public HttpStatus status() {
    return status;
  }
}
