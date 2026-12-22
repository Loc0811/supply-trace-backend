package com.supplytrace.modules.certification.application;

/** Safe machine-readable code only: never carry provider responses or credentials. */
public class ExtractionFailure extends RuntimeException {
  private final boolean retryable;

  public ExtractionFailure(String code) {
    this(code, true);
  }

  public ExtractionFailure(String code, boolean retryable) {
    super(code);
    this.retryable = retryable;
  }

  public boolean retryable() {
    return retryable;
  }

  public String code() {
    return getMessage();
  }
}
