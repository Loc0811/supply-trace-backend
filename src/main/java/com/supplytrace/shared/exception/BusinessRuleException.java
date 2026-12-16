package com.supplytrace.shared.exception;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends DomainException {
  public BusinessRuleException(String message) {
    super(HttpStatus.UNPROCESSABLE_ENTITY, message);
  }
}
