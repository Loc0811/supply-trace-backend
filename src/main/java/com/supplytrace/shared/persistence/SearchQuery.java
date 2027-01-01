package com.supplytrace.shared.persistence;

import com.supplytrace.shared.web.Pageables;
import java.util.*;

/** SQL identifiers/fragments come only from backend code; all input values are bound. */
public final class SearchQuery {
  final String from, alias;
  String where = " where true", order;
  final Map<String, Object> args = new LinkedHashMap<>();

  public SearchQuery(String from, String alias, String order) {
    this.from = " " + from.stripLeading();
    this.alias = alias;
    this.order = order;
  }

  public SearchQuery and(String sql, String key, Object value) {
    where += " and (" + sql + ")";
    args.put(key, value);
    return this;
  }

  public SearchQuery and(String sql) {
    where += " and (" + sql + ")";
    return this;
  }

  public SearchQuery param(String key, Object value) {
    args.put(key, value);
    return this;
  }

  public SearchQuery search(String raw, String id, String... columns) {
    String q = Pageables.normalizeSearch(raw);
    if (q == null) return this;
    if (id != null && Pageables.isUuid(q))
      return and(id + "=:searchId", "searchId", UUID.fromString(q));
    args.put("pattern", "%" + Pageables.escapeLike(q) + "%");
    return and(
        Arrays.stream(columns)
            .map(c -> c + " ilike :pattern escape '!'")
            .collect(java.util.stream.Collectors.joining(" or ")));
  }

  public SearchQuery equal(String column, String value, String... allowed) {
    Pageables.allowed(value, column, allowed);
    return value == null
        ? this
        : and(column + "=:" + column.replace(".", "_"), column.replace(".", "_"), value);
  }

  public SearchQuery statuses(String column, List<String> values, String... allowed) {
    if (values == null || values.isEmpty()) return this;
    var unique = new LinkedHashSet<String>();
    for (String value : values) {
      Pageables.allowed(value, "status", allowed);
      unique.add(value);
    }
    List<String> params = new ArrayList<>();
    int i = 0;
    for (String value : unique) {
      String key = "status" + i++;
      args.put(key, value);
      params.add(":" + key);
    }
    return and(column + " in (" + String.join(",", params) + ")");
  }
}
