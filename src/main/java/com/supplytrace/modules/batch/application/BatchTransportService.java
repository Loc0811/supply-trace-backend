package com.supplytrace.modules.batch.application;

import com.supplytrace.modules.batch.domain.Batch;
import com.supplytrace.modules.batch.infrastructure.*;
import com.supplytrace.shared.exception.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class BatchTransportService {
  private final BatchRepository batches;
  private final BatchOperationsRepository operations;
  private final JdbcTemplate jdbc;

  public record Ref(
      UUID id,
      UUID orderId,
      UUID workspaceId,
      UUID supplierCompanyId,
      UUID supplierProductId,
      UUID unitId,
      BigDecimal preparedQuantity,
      String status,
      String shippingResponsibility) {}

  @Transactional(readOnly = true)
  public Ref peek(UUID id) {
    var rows =
        jdbc.queryForList(
            "select b.*,o.workspace_id,o.shipping_responsibility from batches b join supply_orders"
                + " o on o.id=b.order_id where b.id=?",
            id);
    if (rows.isEmpty()) throw new ResourceNotFoundException("Batch was not found.");
    var r = rows.getFirst();
    return new Ref(
        id,
        (UUID) r.get("order_id"),
        (UUID) r.get("workspace_id"),
        (UUID) r.get("supplier_company_id"),
        (UUID) r.get("supplier_product_id"),
        (UUID) r.get("unit_id"),
        (BigDecimal) r.get("prepared_quantity"),
        (String) r.get("status"),
        (String) r.get("shipping_responsibility"));
  }

  @Transactional(readOnly = true)
  public Map<UUID, String> codes(Collection<UUID> ids) {
    if (ids.isEmpty()) return Map.of();
    var unique = new LinkedHashSet<>(ids);
    String placeholders = String.join(",", Collections.nCopies(unique.size(), "?"));
    Map<UUID, String> codes = new HashMap<>();
    jdbc.query(
        "select id,code from batches where id in (" + placeholders + ")",
        (org.springframework.jdbc.core.RowCallbackHandler)
            row -> codes.put(row.getObject("id", UUID.class), row.getString("code")),
        unique.toArray());
    return codes;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Ref lock(UUID id) {
    var b =
        batches.lock(id).orElseThrow(() -> new ResourceNotFoundException("Batch was not found."));
    var r =
        jdbc.queryForMap(
            "select workspace_id,shipping_responsibility from supply_orders where id=?",
            b.getOrderId());
    return ref(b, (UUID) r.get("workspace_id"), (String) r.get("shipping_responsibility"));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void allocate(UUID id) {
    var b = batches.findById(id).orElseThrow();
    if (!b.getStatus().equals("READY") || operations.allocated(id))
      throw new ConflictException("Batch is not READY or already allocated.");
    b.allocate();
    batches.flush();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void release(UUID id) {
    var b = batches.findById(id).orElseThrow();
    if (!b.getStatus().equals("ALLOCATED"))
      throw new ConflictException("Only allocated cargo can be released.");
    b.release();
    batches.flush();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void load(UUID id) {
    var b = batches.findById(id).orElseThrow();
    if (!b.getStatus().equals("ALLOCATED")) throw new ConflictException("Cargo is not allocated.");
    b.load();
    batches.flush();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void receive(UUID id, BigDecimal quantity) {
    var b = batches.findById(id).orElseThrow();
    if (!b.getStatus().equals("IN_TRANSIT"))
      throw new ConflictException("Batch is not in transit.");
    b.received(quantity.signum() > 0);
    batches.flush();
  }

  private Ref ref(Batch b, UUID ws, String shipping) {
    return new Ref(
        b.getId(),
        b.getOrderId(),
        ws,
        b.getSupplierCompanyId(),
        b.getSupplierProductId(),
        b.getUnitId(),
        b.getPreparedQuantity(),
        b.getStatus(),
        shipping);
  }
}
