package com.supplytrace.shared.exception;

import org.springframework.http.HttpStatus;

public class TooManyRequestsException extends DomainException {
  private final long retryAfterSeconds;

  public TooManyRequestsException(long retryAfterSeconds) {
    super(HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another email.");
    this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
  }

  public long retryAfterSeconds() {
    return retryAfterSeconds;
  }
}
