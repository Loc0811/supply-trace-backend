package com.supplytrace.modules.catalog.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.catalog.api.ProductDtos.*;
import com.supplytrace.modules.catalog.domain.*;
import com.supplytrace.modules.catalog.infrastructure.*;
import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.workspace.application.WorkspaceService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductMappingService {
  private final ProductMappingRepository mappings;
  private final SupplierProductRepository suppliers;
  private final WorkspaceProductRepository products;
  private final ProductService productService;
  private final WorkspaceService workspaces;
  private final CompanyService companies;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final com.supplytrace.shared.outbox.OutboxService outbox;

  @Transactional(readOnly = true, timeout = 5)
  public List<MappingWorkspace> mappingWorkspaces(UUID company, UUID product) {
    suppliers.findByIdAndCompanyId(product, company).orElseThrow(ProductMappingService::missing);
    return mappings.mappingWorkspaces(company, product).stream()
        .map(
            row ->
                new MappingWorkspace(
                    row.workspaceId(),
                    row.workspaceName(),
                    row.ownerCompanyName(),
                    authz.canWorkspace(row.workspaceId(), "WORKSPACE:mapping.request"),
                    row.hasPendingProposal(),
                    row.approvedCount()))
        .toList();
  }

  @Transactional
  public MappingView request(UUID workspace, MappingRequest input) {
    return propose(authz.company().companyId(), input.supplierProductId(), List.of(workspace))
        .getFirst();
  }

  @Transactional
  public List<MappingView> propose(UUID company, UUID product, List<UUID> workspaceIds) {
    companies.lockActiveCompanyWithBundle(company, "SUPPLY");
    requireActiveSource(product, company);
    // All requests acquire the supplier lock first, then each workspace once in UUID order.
    var ordered = workspaceIds.stream().distinct().sorted().toList();
    for (UUID workspace : ordered) {
      workspaces.lockForAccess(workspace);
      authz.require(authz.canWorkspace(workspace, "WORKSPACE:mapping.request"));
      workspaces.requireActiveParticipant(workspace, company);
    }
    if (mappings.activeOrPendingInWorkspaces(ordered, product))
      throw new ConflictException(
          "This supplier product already has a pending or approved mapping in one of the selected"
              + " workspaces.");

    UUID actor = actors.current().userId();
    var proposals = ordered.stream().map(ws -> new ProductMapping(ws, product, actor)).toList();
    mappings.saveAllAndFlush(proposals);
    for (var mapping : proposals) {
      record(actor, company, mapping, "MAPPING_REQUESTED", MappingStatus.PENDING);
      outbox.enqueue(
          "PRODUCT_MAPPING",
          mapping.getId(),
          "domain.events",
          "MAPPING_REQUESTED",
          Map.of(
              "workspaceId",
              mapping.getWorkspaceId(),
              "mappingId",
              mapping.getId(),
              "supplierCompanyId",
              company,
              "requestedBy",
              actor));
    }
    return mappings.views(proposals.stream().map(ProductMapping::getId).toList());
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<MappingView> list(
      UUID workspace, String status, UUID workspaceProductId, Pageable page) {
    Pageables.allowed(status, "status", "PENDING", "APPROVED", "REJECTED", "DISABLED");
    page = Pageables.sanitize(page, Sort.unsorted());
    UUID company = authz.company().companyId();
    return PageResponse.from(
        mappings.visible(
            workspace,
            company,
            workspaces.ownerCompany(workspace).equals(company)
                || authz.canWorkspace(workspace, "WORKSPACE:mapping.approve"),
            status,
            workspaceProductId,
            page));
  }

  @Transactional
  public MappingView approve(UUID workspace, UUID id, ApproveRequest input) {
    // Lock the supplier before the workspace, then read the mapping's current state.
    UUID company =
        mappings.sourceCompany(workspace, id).orElseThrow(ProductMappingService::missing);
    companies.lockActiveCompanyWithBundle(company, "SUPPLY");
    workspaces.lockForAccess(workspace);
    workspaces.requireActiveParticipant(workspace, company);
    var mapping = load(workspace, id, MappingStatus.PENDING);
    requireActiveSource(mapping.getSupplierProductId(), company);

    UUID target = input.workspaceProductId();
    if (target == null && input.newWorkspaceProduct() == null)
      throw new BusinessRuleException("A workspace product is required for approval.");
    if (target != null && input.newWorkspaceProduct() != null)
      throw new BusinessRuleException("Choose an existing product or create a new one, not both.");
    if (input.newWorkspaceProduct() != null) {
      authz.require(authz.canWorkspace(workspace, "WORKSPACE:product.manage"));
      target = productService.createProduct(workspace, input.newWorkspaceProduct()).id();
    } else {
      requireActiveTarget(workspace, target);
    }
    requireAvailablePair(mapping, target);
    if (mappings.companyTargetApprovedExists(workspace, company, target, mapping.getId()))
      throw new ConflictException(
          "This supplier company already has an approved product linked to the selected workspace"
              + " product.");
    mapping.approve(target, actors.current().userId(), input.note());
    return saveAndView(mapping, "MAPPING_APPROVED", MappingStatus.PENDING);
  }

  @Transactional
  public MappingView reject(UUID workspace, UUID id, String note) {
    workspaces.lockForAccess(workspace);
    var mapping = load(workspace, id, MappingStatus.PENDING);
    mapping.reject(note);
    return saveAndView(mapping, "MAPPING_REJECTED", MappingStatus.PENDING);
  }

  @Transactional
  public MappingView disable(UUID workspace, UUID id, String note) {
    workspaces.lockForAccess(workspace);
    var mapping = load(workspace, id, MappingStatus.APPROVED);
    mapping.disable(note);
    return saveAndView(mapping, "MAPPING_DISABLED", MappingStatus.APPROVED);
  }

  private ProductMapping load(UUID workspace, UUID id, MappingStatus required) {
    var mapping =
        mappings.findByIdAndWorkspaceId(id, workspace).orElseThrow(ProductMappingService::missing);
    if (mapping.getStatus() != required)
      throw new ConflictException(
          required == MappingStatus.APPROVED
              ? "Only approved mappings can be disabled."
              : "Only pending mappings can be reviewed.");
    return mapping;
  }

  private void requireActiveSource(UUID source, UUID company) {
    var product =
        suppliers.findByIdAndCompanyId(source, company).orElseThrow(ProductMappingService::missing);
    if (product.getStatus() != CatalogStatus.ACTIVE)
      throw new BusinessRuleException("Both products must be active.");
  }

  private void requireActiveTarget(UUID workspace, UUID target) {
    var product =
        products
            .findByIdAndWorkspaceId(target, workspace)
            .orElseThrow(ProductMappingService::missing);
    if (product.getStatus() != CatalogStatus.ACTIVE)
      throw new BusinessRuleException("Both products must be active.");
  }

  private void requireAvailablePair(ProductMapping mapping, UUID target) {
    if (mappings.activePairExists(mapping.getSupplierProductId(), target, mapping.getId()))
      throw new ConflictException("Mapping is already pending or approved.");
  }

  private MappingView saveAndView(ProductMapping mapping, String action, MappingStatus previous) {
    mappings.saveAndFlush(mapping);
    record(actors.current().userId(), authz.company().companyId(), mapping, action, previous);
    UUID supplierCompany =
        mappings.sourceCompany(mapping.getWorkspaceId(), mapping.getId()).orElse(null);
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("workspaceId", mapping.getWorkspaceId());
    payload.put("mappingId", mapping.getId());
    payload.put("requestedBy", mapping.getRequestedBy());
    if (supplierCompany != null) payload.put("supplierCompanyId", supplierCompany);
    outbox.enqueue("PRODUCT_MAPPING", mapping.getId(), "domain.events", action, payload);
    return mappings
        .view(mapping.getWorkspaceId(), mapping.getId())
        .orElseThrow(ProductMappingService::missing);
  }

  private void record(
      UUID actor, UUID company, ProductMapping mapping, String action, MappingStatus previous) {
    audit.record(
        actor,
        company,
        mapping.getWorkspaceId(),
        action,
        "PRODUCT_MAPPING",
        mapping.getId(),
        Map.of("previousStatus", previous.name(), "status", mapping.getStatus().name()));
  }

  private static ResourceNotFoundException missing() {
    return new ResourceNotFoundException("Mapping or product was not found in this scope.");
  }
}
