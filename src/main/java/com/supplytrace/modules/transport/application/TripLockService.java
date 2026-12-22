package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.batch.application.BatchTransportService;
import com.supplytrace.modules.procurement.application.ProcurementTransportService;
import com.supplytrace.modules.transport.domain.Trip;
import com.supplytrace.modules.transport.infrastructure.*;
import com.supplytrace.shared.exception.*;
import jakarta.persistence.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** Global lock order: metadata -> Orders -> Trip -> Stops -> Batches -> Cargo -> assignments. */
@Service
@RequiredArgsConstructor
public class TripLockService {
  private final TripRepository trips;
  private final TransportOperations operations;
  private final ProcurementTransportService procurement;
  private final BatchTransportService batches;
  private final AuthorizationService authz;
  private final EntityManager entities;

  @Transactional(propagation = Propagation.MANDATORY)
  public Trip lock(UUID id, UUID extraBatch, UUID extraCarrier, UUID extraWorkspace) {
    return lock(id, extraBatch, extraCarrier, extraWorkspace, false);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Trip lockReferences(UUID id, UUID extraBatch, UUID extraCarrier, UUID extraWorkspace) {
    return lock(id, extraBatch, extraCarrier, extraWorkspace, true);
  }

  private Trip lock(
      UUID id, UUID extraBatch, UUID extraCarrier, UUID extraWorkspace, boolean referencesChange) {
    var meta = operations.meta(id);
    Set<UUID> companies = new TreeSet<>(),
        workspaces = new TreeSet<>(operations.workspaceIds(id)),
        orders = new TreeSet<>(operations.orderIds(id));
    UUID actorCompany = authz.company().companyId();
    companies.add(actorCompany);
    for (String k :
        List.of("organizer_company_id", "pickup_supplier_company_id", "carrier_company_id"))
      if (meta.get(k) != null) companies.add((UUID) meta.get(k));
    if (extraCarrier != null) companies.add(extraCarrier);
    if (extraWorkspace != null) workspaces.add(extraWorkspace);
    if (extraBatch != null) {
      var b = batches.peek(extraBatch);
      companies.add(b.supplierCompanyId());
      workspaces.add(b.workspaceId());
      orders.add(b.orderId());
    }
    for (UUID ws : workspaces) companies.add(operations.workspaceOwner(ws));
    for (UUID c : companies) operations.lockCompany(c);
    for (UUID ws : workspaces) operations.lockWorkspace(ws, companies);
    operations.requireActiveCompany(actorCompany);
    for (UUID order : orders) procurement.lockReferencedOrder(order);
    var trip =
        trips.lock(id).orElseThrow(() -> new ResourceNotFoundException("Trip was not found."));
    if (trip.getVersion().longValue() != ((Number) meta.get("version")).longValue())
      throw new ConflictException("Trip changed while locking its manifest; retry.");
    if (referencesChange) entities.lock(trip, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    return trip;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Trip lockReferences(UUID id) {
    return lockReferences(id, null, null, null);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Trip lock(UUID id) {
    return lock(id, null, null, null);
  }
}
