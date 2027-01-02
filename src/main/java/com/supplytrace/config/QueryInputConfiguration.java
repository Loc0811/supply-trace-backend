package com.supplytrace.config;

import com.supplytrace.shared.exception.BadRequestException;
import com.supplytrace.shared.web.Pageables;
import jakarta.servlet.http.*;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
public class QueryInputConfiguration implements WebMvcConfigurer {
  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(new Guard()).addPathPatterns("/api/v1/**");
  }

  private static class Guard implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest r, HttpServletResponse response, Object handler) {
      if (!r.getMethod().equals("GET")) return true;
      for (var parameter : r.getParameterMap().entrySet()) {
        if (parameter.getValue().length > 1
            && !(parameter.getKey().equals("status") && r.getRequestURI().endsWith("/batches")))
          throw bad("Duplicate " + parameter.getKey() + " parameter.");
      }
      if (r.getParameterMap().containsKey("sort")) throw bad("Invalid query or sort parameter.");
      long size = number(r, "size", 20, 1, Integer.MAX_VALUE),
          page = number(r, "page", 0, 0, Integer.MAX_VALUE);
      if (page * Math.min(size, 100) > Pageables.MAX_OFFSET
          || number(r, "offset", 0, 0, Long.MAX_VALUE) > Pageables.MAX_OFFSET)
        throw bad("Requested page exceeds maximum offset. Narrow your filters.");
      for (String key : List.of("q", "keyword", "action", "entityType"))
        Pageables.normalizeSearch(one(r, key));
      number(r, "limit", 10, 1, 50);
      enumValue(r, "sortDir", "desc", "asc");
      enumValue(r, "sortBy", "created_desc", "delivery_deadline_asc", "delivery_deadline_desc");
      enumValue(r, "relation", "owned", "partner");
      enumValue(r, "scope", "SUPPLY", "TRANSPORT", "DISTRIBUTION");
      enumValue(r, "selectionMethod", "INTERNAL", "DIRECT", "BIDDING");
      enumValue(r, "shippingResponsibility", "SUPPLIER_ARRANGED", "BUYER_PICKUP");
      enumValue(r, "unreadOnly", "true", "false");
      enumValue(r, "disposition", "inline", "attachment");
      String path = r.getRequestURI(), status = r.getParameter("status");
      if (status != null) {
        String[] statuses = statuses(path);
        String[] values = r.getParameterValues("status");
        if (!path.endsWith("/batches") && values.length != 1) throw bad("Invalid status.");
        for (String value : values)
          for (String s : value.split(",", -1)) Pageables.allowed(s, "status", statuses);
      }
      for (String[] pair :
          List.of(
              new String[] {"from", "to"},
              new String[] {"deliveryDeadlineFrom", "deliveryDeadlineTo"})) {
        String from = one(r, pair[0]), to = one(r, pair[1]);
        try {
          Pageables.range(
              from == null ? null : Instant.parse(from), to == null ? null : Instant.parse(to));
        } catch (java.time.DateTimeException ex) {
          throw bad("Invalid date range.");
        }
      }
      return true;
    }

    private String[] statuses(String p) {
      String values;
      if (p.endsWith("/batches"))
        values = "PREPARING READY ALLOCATED IN_TRANSIT RECEIVED REJECTED_ON_DELIVERY CANCELLED";
      else if (p.endsWith("/supply-orders"))
        values = "DRAFT OPEN_DIRECT OPEN_FOR_BIDDING BIDDING_CLOSED AWARDED COMPLETED CANCELLED";
      else if (p.endsWith("/trips"))
        values =
            "DRAFT MANIFEST_LOCKED OPEN_DIRECT OPEN_FOR_BIDDING BIDDING_CLOSED CARRIER_ASSIGNED"
                + " IN_TRANSIT COMPLETED CANCELLED";
      else if (p.endsWith("/certificates")) values = "DRAFT SUBMITTED APPROVED REJECTED REVOKED";
      else if (p.endsWith("/production-cycles")) values = "ACTIVE COMPLETED CANCELLED";
      else if (p.endsWith("/vehicles")) values = "ACTIVE MAINTENANCE INACTIVE";
      else if (p.endsWith("/admin/users")) values = "ACTIVE SUSPENDED DISABLED";
      else if (p.endsWith("/admin/companies")) values = "ACTIVE SUSPENDED ARCHIVED";
      else if (p.matches(".*/workspaces/[^/]+/companies")) values = "ACTIVE SUSPENDED LEFT";
      else if (p.matches(".*/workspaces/[^/]+/members")) values = "ACTIVE REVOKED";
      else if (p.endsWith("/product-mappings")) values = "PENDING APPROVED REJECTED DISABLED";
      else values = "ACTIVE INACTIVE";
      return values.split(" ");
    }

    private void enumValue(HttpServletRequest r, String key, String... values) {
      Pageables.allowed(one(r, key), key, values);
    }

    private String one(HttpServletRequest r, String key) {
      String[] values = r.getParameterValues(key);
      if (values == null) return null;
      if (values.length != 1) throw bad("Duplicate " + key + " parameter.");
      return values[0];
    }

    private long number(HttpServletRequest r, String key, long fallback, long min, long max) {
      String raw = one(r, key);
      if (raw == null) return fallback;
      try {
        if (!raw.matches("[0-9]{1,19}")) throw bad("Invalid " + key + ".");
        long v = Long.parseLong(raw);
        if (v < min || v > max) throw bad("Invalid " + key + ".");
        return v;
      } catch (NumberFormatException ex) {
        throw bad("Invalid " + key + ".");
      }
    }

    private BadRequestException bad(String m) {
      return new BadRequestException(m);
    }
  }
}
