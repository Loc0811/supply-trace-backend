package com.supplytrace.shared.idempotency;

import java.lang.annotation.*;

/** Documents endpoints that explicitly execute through IdempotencyService (no hidden AOP). */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {
  String value();
}
