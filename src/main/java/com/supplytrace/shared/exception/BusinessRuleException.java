package com.supplytrace.shared.exception;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends DomainException {
  protected BusinessRuleException(HttpStatus status, String message) {
    super(status, message);
  }

  public BusinessRuleException(String message) {
    super(HttpStatus.UNPROCESSABLE_ENTITY, message);
  }
}
