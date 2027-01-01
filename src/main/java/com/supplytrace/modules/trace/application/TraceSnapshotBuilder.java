package com.supplytrace.modules.trace.application;

import com.supplytrace.modules.trace.api.TraceDtos.*;
import com.supplytrace.modules.trace.infrastructure.TraceQueries;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.*;
import tools.jackson.databind.node.ObjectNode;

@Component
@RequiredArgsConstructor
public class TraceSnapshotBuilder {
  private final TraceQueries queries;
  private final ObjectMapper json;
  private static final Set<String> SPEC =
      Set.of(
          "grade",
          "variety",
          "origin",
          "packaging",
          "netWeight",
          "ingredients",
          "storageInstructions",
          "certificationStandard");

  public History build(Map<String, Object> c) {
    var snapshot = json.readTree(c.get("product_snapshot").toString());
    var spec = json.createObjectNode();
    var source = snapshot.path("specification");
    for (var key : SPEC) {
      var value = source.get(key);
      if (value != null
          && (value.isString() && value.asString().length() <= 2000
              || value.isNumber()
              || value.isBoolean())) spec.set(key, value);
    }
    UUID cycle = (UUID) c.get("production_cycle_id");
    var cycles = queries.cycle(cycle);
    Cycle production =
        cycles.isEmpty()
            ? null
            : new Cycle(
                (String) cycles.getFirst().get("name"),
                (String) cycles.getFirst().get("production_type"),
                TraceQueries.date(cycles.getFirst().get("started_on")),
                TraceQueries.date(cycles.getFirst().get("ended_on")));
    var journals =
        queries.journals(cycle).stream()
            .map(
                r ->
                    new Journal(
                        (String) r.get("name"),
                        TraceQueries.instant(r.get("occurred_at")),
                        publicData(
                            json.readTree(r.get("field_schema").toString()),
                            json.readTree(r.get("data").toString()))))
            .toList();
    var batchCertificates =
        queries.certificates((UUID) c.get("id")).stream().map(this::certificate).toList();
    var batchCertificateIds =
        batchCertificates.stream()
            .map(Certificate::certificateId)
            .collect(java.util.stream.Collectors.toSet());
    var companyRows = new ArrayList<Map<String, Object>>();
    if (c.get("carrier_company_id") != null)
      companyRows.addAll(
          queries.companyCertificates((UUID) c.get("carrier_company_id"), "TRANSPORT"));
    if (c.get("distributor_company_id") != null)
      companyRows.addAll(
          queries.companyCertificates((UUID) c.get("distributor_company_id"), "DISTRIBUTION"));
    var companyCertificates =
        companyRows.stream()
            .map(this::certificate)
            .filter(cert -> batchCertificateIds.add(cert.certificateId()))
            .toList();
    return new History(
        1,
        (String) c.get("code"),
        (UUID) c.get("supplier_company_id"),
        (UUID) c.get("carrier_company_id"),
        (UUID) c.get("distributor_company_id"),
        (UUID) c.get("workspace_id"),
        (UUID) c.get("supplier_product_id"),
        (UUID) c.get("workspace_product_id"),
        new Product(
            snapshot.path("name").asString(""),
            snapshot.path("code").asString(""),
            spec,
            (String) c.get("unit_code"),
            (String) c.get("unit_name")),
        production,
        journals,
        batchCertificates,
        companyCertificates,
        queries.milestones(c).stream()
            .map(
                r ->
                    new Milestone(
                        (String) r.get("event_type"),
                        (String) r.get("area_name_snapshot"),
                        TraceQueries.instant(r.get("occurred_at"))))
            .toList(),
        new Receipt(
            TraceQueries.instant(c.get("received_at")),
            (BigDecimal) c.get("received_quantity"),
            (String) c.get("unit_code")));
  }

  private JsonNode publicData(JsonNode schema, JsonNode source) {
    ObjectNode out = json.createObjectNode();
    for (var field : schema.path("fields")) {
      String key = field.path("key").asString("");
      if (!field.path("publicTrace").asBoolean(false)
          || key.toLowerCase(java.util.Locale.ROOT)
              .matches(
                  ".*(price|cost|bid|phone|email|contact|staff|employee|driver|user|gps|latitude|longitude|coordinate|address|pod|token|secret).*"))
        continue;
      var value = source.get(key);
      if (value != null
          && !value.isObject()
          && !value.isArray()
          && (!value.isString() || value.asString().length() <= 2000)) out.set(key, value);
    }
    return out;
  }

  private Certificate certificate(Map<String, Object> r) {
    boolean revoked = "REVOKED".equals(r.get("status"));
    return new Certificate(
        (UUID) r.get("certificate_id"),
        (UUID) r.get("company_id"),
        (String) r.get("scope"),
        (String) r.get("name"),
        (String) r.get("number"),
        (String) r.get("issuer"),
        (String) r.get("scope_description"),
        TraceQueries.date(r.get("valid_from")),
        TraceQueries.date(r.get("valid_until")),
        revoked,
        revoked);
  }
}
