package com.supplytrace.modules.production.application;

import com.supplytrace.shared.exception.BusinessRuleException;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Small, deliberately flat schema language. Versions are immutable; this is not general JSON
 * Schema.
 */
@Component
public class FieldSchemaValidator {
  private static final Set<String> TYPES = Set.of("string", "number", "date", "boolean", "enum");

  public void validateDefinition(JsonNode schema) {
    if (!schema.isObject()
        || schema.size() != 1
        || !schema.has("fields")
        || !schema.get("fields").isArray()
        || schema.get("fields").size() > 20)
      fail("schema.fields must be an array of at most 20 fields.");
    Set<String> keys = new HashSet<>();
    for (var f : schema.get("fields")) {
      if (!f.isObject()) fail("Each field must be an object.");
      for (String k : f.propertyNames())
        if (!Set.of("key", "label", "type", "required", "options", "publicTrace").contains(k))
          fail("Unknown schema attribute: " + k);
      if (f.has("publicTrace") && !f.get("publicTrace").isBoolean())
        fail("publicTrace must be boolean.");
      String key = text(f, "key", 50), type = text(f, "type", 20);
      text(f, "label", 150);
      if (!key.matches("[a-z][a-z0-9_]{0,49}") || !keys.add(key))
        fail("Invalid or duplicate key: " + key);
      if (!TYPES.contains(type) || !f.has("required") || !f.get("required").isBoolean())
        fail("Invalid type/required for " + key);
      if (type.equals("enum")) {
        var options = f.get("options");
        if (options == null || !options.isArray() || options.isEmpty() || options.size() > 50)
          fail("Enum options required: " + key);
        Set<String> unique = new HashSet<>();
        for (var o : options)
          if (!o.isString()
              || o.asString().isBlank()
              || o.asString().length() > 200
              || !unique.add(o.asString())) fail("Invalid enum option: " + key);
      } else if (f.has("options")) fail("Only enum fields may define options.");
    }
  }

  public void validateData(JsonNode schema, JsonNode data) {
    validateDefinition(schema);
    if (!data.isObject()) fail("data must be a flat object.");
    Map<String, JsonNode> fields = new HashMap<>();
    for (var f : schema.get("fields")) fields.put(f.get("key").asString(), f);
    for (String k : data.propertyNames())
      if (!fields.containsKey(k)) fail("Unknown data field: " + k);
    for (var e : fields.entrySet()) {
      String k = e.getKey();
      var f = e.getValue();
      var v = data.get(k);
      if (v == null || v.isNull()) {
        if (f.get("required").asBoolean()) fail("Required field: " + k);
        continue;
      }
      boolean valid =
          switch (f.get("type").asString()) {
            case "string" ->
                v.isString()
                    && v.asString().length() <= 4000
                    && (!f.get("required").asBoolean() || !v.asString().isBlank());
            case "number" -> v.isNumber();
            case "boolean" -> v.isBoolean();
            case "date" -> date(v);
            case "enum" -> {
              boolean found = false;
              for (var o : f.get("options")) if (o.equals(v)) found = true;
              yield found;
            }
            default -> false;
          };
      if (!valid) fail("Invalid value/type for field: " + k);
    }
  }

  private boolean date(JsonNode v) {
    try {
      return v.isString()
          && v.asString().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")
          && LocalDate.parse(v.asString()) != null;
    } catch (DateTimeException e) {
      return false;
    }
  }

  private String text(JsonNode node, String k, int max) {
    var v = node.get(k);
    if (v == null || !v.isString() || v.asString().isBlank() || v.asString().length() > max)
      fail("Invalid schema field: " + k);
    return v.asString();
  }

  private void fail(String message) {
    throw new BusinessRuleException(message);
  }
}
