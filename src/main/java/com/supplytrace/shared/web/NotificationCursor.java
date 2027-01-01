package com.supplytrace.shared.web;

import com.supplytrace.shared.exception.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

public record NotificationCursor(Instant time, UUID id) {
  public String encode() {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(
            (time.getEpochSecond() + ":" + time.getNano() + ":" + id)
                .getBytes(StandardCharsets.UTF_8));
  }

  public static NotificationCursor decode(String value) {
    if (value == null) return null;
    try {
      if (value.length() > 180 || !value.matches("[A-Za-z0-9_-]+"))
        throw new IllegalArgumentException();
      String decoded = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
      String[] fields = decoded.split(":", -1);
      if (fields.length != 3
          || !fields[0].matches("-?[0-9]{1,12}")
          || !fields[1].matches("[0-9]{1,9}")
          || !Pageables.isUuid(fields[2])) throw new IllegalArgumentException();
      long seconds = Long.parseLong(fields[0]);
      int nanos = Integer.parseInt(fields[1]);
      if (nanos > 999999999) throw new IllegalArgumentException();
      var cursor =
          new NotificationCursor(Instant.ofEpochSecond(seconds, nanos), UUID.fromString(fields[2]));
      Pageables.range(cursor.time(), cursor.time());
      if (!cursor.encode().equals(value)) throw new IllegalArgumentException();
      return cursor;
    } catch (IllegalArgumentException | java.time.DateTimeException ex) {
      throw new BadRequestException("Invalid notification cursor.");
    }
  }
}
