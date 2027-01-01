package com.supplytrace.shared.exception;

import org.springframework.http.HttpStatus;

public class EmailNotVerifiedException extends DomainException {
  public EmailNotVerifiedException() {
    super(HttpStatus.FORBIDDEN, "Email has not been verified.");
  }
}
