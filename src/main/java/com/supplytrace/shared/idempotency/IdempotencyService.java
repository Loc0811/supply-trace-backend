package com.supplytrace.shared.idempotency;

import com.supplytrace.shared.exception.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.*;

@Service
@RequiredArgsConstructor
public class IdempotencyService {
  private final IdempotencyRequestRepository requests;
  private final ObjectMapper json;

  @Transactional
  public ResponseEntity<JsonNode> execute(
      UUID user, String operation, String key, Object input, int responseStatus, Supplier<?> work) {
    if (key == null)
      return ResponseEntity.status(responseStatus).body(json.valueToTree(work.get()));
    if (!key.matches("[A-Za-z0-9._:-]{1,150}"))
      throw new BusinessRuleException(
          "Idempotency-Key must contain 1–150 letters, digits, dots, underscores, colons or"
              + " hyphens.");
    if (!requests.tryLock(user + ":" + operation + ":" + key))
      throw new ConflictException("This request is processing.");
    String hash = hash(canonical(json.valueToTree(input)));
    var old = requests.findByUserIdAndOperationAndIdempotencyKey(user, operation, key);
    if (old.isPresent() && !old.get().getExpiresAt().isAfter(Instant.now())) {
      requests.delete(old.get());
      requests.flush();
      old = Optional.empty();
    }
    if (old.isPresent()) {
      var row = old.get();
      if (!row.getRequestHash().equals(hash))
        throw new ConflictException("Idempotency-Key was used for different request content.");
      if (!"COMPLETED".equals(row.getStatus()))
        throw new ConflictException("This request is processing.");
      return ResponseEntity.status(row.getResponseStatus())
          .body(json.readTree(row.getResponseBody()));
    }
    var row = requests.saveAndFlush(new IdempotencyRequest(user, operation, key, hash));
    JsonNode output = json.valueToTree(work.get());
    rejectSecrets(output, "PUBLISH_TRACE".equals(operation));
    row.complete(responseStatus, json.writeValueAsString(output));
    return ResponseEntity.status(responseStatus).body(output);
  }

  private String canonical(JsonNode node) {
    if (node.isObject()) {
      var keys = new ArrayList<String>();
      keys.addAll(node.propertyNames());
      Collections.sort(keys);
      return "{"
          + String.join(
              ",",
              keys.stream()
                  .map(k -> json.writeValueAsString(k) + ":" + canonical(node.get(k)))
                  .toList())
          + "}";
    }
    if (node.isArray()) {
      var values = new ArrayList<String>();
      node.forEach(v -> values.add(canonical(v)));
      return "[" + String.join(",", values) + "]";
    }
    return json.writeValueAsString(node);
  }

  private void rejectSecrets(JsonNode node) {
    rejectSecrets(node, false);
  }

  private void rejectSecrets(JsonNode node, boolean tracePublicationRoot) {
    if (node.isObject())
      node.properties()
          .forEach(
              e -> {
                String key = e.getKey().toLowerCase(Locale.ROOT);
                boolean publicTraceCode =
                    tracePublicationRoot
                        && e.getKey().equals("publicToken")
                        && e.getValue().isString()
                        && e.getValue().asString().matches("[A-Za-z0-9_-]{43}");
                if (key.contains("password")
                    || key.contains("token") && !publicTraceCode
                    || key.contains("secret"))
                  throw new IllegalStateException(
                      "Sensitive responses cannot be stored by idempotency.");
                rejectSecrets(e.getValue());
              });
    else if (node.isArray()) node.forEach(this::rejectSecrets);
  }

  private String hash(String text) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
