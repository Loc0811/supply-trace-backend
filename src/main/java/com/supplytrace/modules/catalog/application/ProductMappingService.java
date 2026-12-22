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
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductMappingService {
  private final ProductMappingRepository mappings;
  private final SupplierProductRepository suppliers;
  private final WorkspaceProductRepository products;
  private final WorkspaceService workspaces;
  private final CompanyService companies;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;

  @Transactional
  public MappingView request(UUID workspace, MappingRequest input) {
    UUID company = authz.company().companyId();
    companies.lockActiveCompanyWithBundle(company, "SUPPLY");
    workspaces.lockForAccess(workspace);
    workspaces.requireActiveParticipant(workspace, company);
    var source =
        suppliers
            .findByIdAndCompanyId(input.supplierProductId(), company)
            .orElseThrow(() -> missing());
    var target =
        products
            .findByIdAndWorkspaceId(input.workspaceProductId(), workspace)
            .orElseThrow(() -> missing());
    active(source.getStatus(), target.getStatus());
    var existing =
        mappings.findBySupplierProductIdAndWorkspaceProductId(source.getId(), target.getId());
    var mapping =
        existing.orElseGet(
            () -> new ProductMapping(source.getId(), target.getId(), actors.current().userId()));
    String previous = mapping.getStatus().name();
    if (existing.isPresent()) {
      if (mapping.getStatus() != MappingStatus.REJECTED
          && mapping.getStatus() != MappingStatus.DISABLED)
        throw new ConflictException("Mapping is already pending or approved.");
      mapping.requestAgain(actors.current().userId());
    }
    if (workspaces.ownerCompany(workspace).equals(company)
        && authz.canWorkspace(workspace, "WORKSPACE:mapping.approve"))
      mapping.review(
          MappingStatus.APPROVED,
          actors.current().userId(),
          "Internal mapping approved by authorized requester.");
    mappings.saveAndFlush(mapping);
    record(workspace, mapping, "MAPPING_REQUESTED", previous);
    return MappingView.from(mapping);
  }

  @Transactional(readOnly = true)
  public PageResponse<MappingView> list(UUID workspace, Pageable page) {
    UUID company = authz.company().companyId();
    return PageResponse.from(
        mappings
            .visible(workspace, company, workspaces.ownerCompany(workspace).equals(company), page)
            .map(MappingView::from));
  }

  @Transactional
  public MappingView review(UUID workspace, UUID id, MappingStatus next, String note) {
    // A scalar lookup avoids caching an unlocked mapping in Hibernate before serialization.
    UUID company =
        mappings.sourceCompany(workspace, id).orElseThrow(ProductMappingService::missing);
    if (next == MappingStatus.APPROVED) companies.lockActiveCompanyWithBundle(company, "SUPPLY");
    workspaces.lockForAccess(workspace);
    if (next == MappingStatus.APPROVED) workspaces.requireActiveParticipant(workspace, company);
    var mapping = mappings.findById(id).orElseThrow(ProductMappingService::missing);
    var target =
        products
            .findByIdAndWorkspaceId(mapping.getWorkspaceProductId(), workspace)
            .orElseThrow(ProductMappingService::missing);
    var source =
        suppliers
            .findById(mapping.getSupplierProductId())
            .orElseThrow(ProductMappingService::missing);
    String previous = mapping.getStatus().name();
    if (next == MappingStatus.DISABLED) {
      if (mapping.getStatus() != MappingStatus.APPROVED)
        throw new ConflictException("Only approved mappings can be disabled.");
    } else {
      if (mapping.getStatus() != MappingStatus.PENDING)
        throw new ConflictException("Only pending mappings can be reviewed.");
      if (next == MappingStatus.APPROVED) active(source.getStatus(), target.getStatus());
    }
    mapping.review(next, actors.current().userId(), note);
    record(workspace, mapping, "MAPPING_" + next.name(), previous);
    return MappingView.from(mapping);
  }

  private void record(UUID workspace, ProductMapping m, String action, String previous) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        workspace,
        action,
        "PRODUCT_MAPPING",
        m.getId(),
        Map.of("previousStatus", previous, "status", m.getStatus().name()));
  }

  private void active(CatalogStatus a, CatalogStatus b) {
    if (a != CatalogStatus.ACTIVE || b != CatalogStatus.ACTIVE)
      throw new BusinessRuleException("Both products must be active.");
  }

  private static ResourceNotFoundException missing() {
    return new ResourceNotFoundException("Mapping or product was not found in this scope.");
  }
}
