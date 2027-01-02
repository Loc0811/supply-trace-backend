package com.supplytrace.shared.web;

import com.supplytrace.shared.exception.BadRequestException;
import java.time.Instant;
import java.util.*;
import java.util.function.LongSupplier;
import org.springframework.data.domain.*;

public final class Pageables {
  public static final int MAX_PAGE_SIZE = 100, DEFAULT_PAGE_SIZE = 20, MAX_SEARCH_LENGTH = 100;
  public static final long MAX_OFFSET = 10_000L;

  private Pageables() {}

  public static Pageable sanitize(Pageable page, Sort fixedSort) {
    if (page != null && page.getSort().isSorted())
      throw new BadRequestException(
          "Use the documented sortBy or sortDir parameter instead of sort.");
    if (page == null || page.isUnpaged()) return PageRequest.of(0, DEFAULT_PAGE_SIZE, fixedSort);
    int number = page.getPageNumber(), size = Math.min(MAX_PAGE_SIZE, page.getPageSize());
    if (number < 0 || size < 1) throw new BadRequestException("Invalid page or size.");
    if ((long) number * size > MAX_OFFSET)
      throw new BadRequestException("Requested page exceeds maximum offset. Narrow your filters.");
    return PageRequest.of(number, size, fixedSort);
  }

  public static String normalizeSearch(String raw) {
    if (raw == null) return null;
    String value = raw.trim();
    if (value.length() > MAX_SEARCH_LENGTH)
      throw new BadRequestException("Search query is too long.");
    return value.isEmpty() ? null : value;
  }

  public static String escapeLike(String value) {
    return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
  }

  public static boolean isUuid(String value) {
    return value != null
        && value.matches(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
  }

  public static String allowed(String value, String name, String... allowed) {
    if (value == null) return null;
    if (!Set.of(allowed).contains(value)) throw new BadRequestException("Invalid " + name + ".");
    return value;
  }

  public static void range(Instant from, Instant to) {
    Instant min = Instant.parse("0001-01-01T00:00:00Z"),
        max = Instant.parse("9999-12-31T23:59:59.999999Z");
    if (from != null && (from.isBefore(min) || from.isAfter(max))
        || to != null && (to.isBefore(min) || to.isAfter(max))
        || from != null && to != null && from.isAfter(to))
      throw new BadRequestException("Invalid date range.");
  }

  public static <T> PageResponse<T> response(List<T> rows, Pageable page, LongSupplier count) {
    long total =
        page.getPageNumber() == 0 && rows.size() < page.getPageSize()
            ? rows.size()
            : count.getAsLong();
    return new PageResponse<>(
        rows,
        page.getPageNumber(),
        page.getPageSize(),
        total,
        (int) ((total + page.getPageSize() - 1) / page.getPageSize()));
  }

  public static <T> Page<T> entityPage(List<T> rows, Pageable page, LongSupplier count) {
    long total =
        page.getPageNumber() == 0 && rows.size() < page.getPageSize()
            ? rows.size()
            : count.getAsLong();
    return new PageImpl<>(rows, page, total);
  }
}
