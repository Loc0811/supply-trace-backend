package com.supplytrace.modules.trace.infrastructure;

import com.supplytrace.shared.events.DomainEvent;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TraceInvalidationQueries {
  private final NamedParameterJdbcTemplate jdbc;

  public List<String> tokens(DomainEvent e, long offset) {
    String filter =
        switch (e.type()) {
          case "TRACE_PUBLICATION_CHANGED" -> "p.id=:id";
          case "COMPANY_RENAMED" ->
              "(p.history_snapshot @> jsonb_build_object('supplierCompanyId',cast(:id as text)) or"
                  + " p.history_snapshot @> jsonb_build_object('carrierCompanyId',cast(:id as"
                  + " text)) or p.history_snapshot @>"
                  + " jsonb_build_object('distributorCompanyId',cast(:id as text)))";
          case "WORKSPACE_RENAMED" ->
              "p.history_snapshot @> jsonb_build_object('workspaceId',cast(:id as text))";
          case "SUPPLIER_PRODUCT_RENAMED", "SUPPLIER_PRODUCT_IMAGE_CHANGED" ->
              "p.history_snapshot @> jsonb_build_object('supplierProductId',cast(:id as text))";
          case "WORKSPACE_PRODUCT_RENAMED", "WORKSPACE_PRODUCT_IMAGE_CHANGED" ->
              "p.history_snapshot @> jsonb_build_object('workspaceProductId',cast(:id as text))";
          case "CERTIFICATE_REVOKED" ->
              "(p.history_snapshot @>"
                  + " jsonb_build_object('certificates',jsonb_build_array(jsonb_build_object('certificateId',cast(:id"
                  + " as text)))) or p.history_snapshot @>"
                  + " jsonb_build_object('companyCertificates',jsonb_build_array(jsonb_build_object('certificateId',cast(:id"
                  + " as text)))))";
          default -> "false";
        };
    return jdbc.queryForList(
        "select p.public_token from trace_publications p where "
            + filter
            + " order by p.id limit 100 offset :offset",
        Map.of("id", e.aggregateId(), "offset", offset),
        String.class);
  }
}
