package com.supplytrace.modules.catalog.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.catalog.api.ProductDtos.*;
import com.supplytrace.modules.catalog.domain.*;
import com.supplytrace.modules.catalog.infrastructure.*;
import com.supplytrace.modules.company.application.CompanyService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.modules.workspace.application.WorkspaceService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import com.supplytrace.shared.web.SearchFilters;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.*;

@Service
@RequiredArgsConstructor
public class ProductService {
  private final SearchQueryRepository searches;
  private final SupplierProductRepository suppliers;
  private final WorkspaceProductRepository products;
  private final CatalogUsageRepository usage;
  private final CatalogService catalog;
  private final CompanyService companies;
  private final WorkspaceService workspaces;
  private final CurrentActorProvider actors;
  private final AuthorizationService authz;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final StorageService storage;
  private final ObjectMapper json;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<SupplierView> suppliers(
      UUID company, SearchFilters.Basic filter, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    var spec =
        new SearchQuery(" from supplier_products x", "x", "x.created_at desc,x.id desc")
            .and("x.company_id=:scope", "scope", company)
            .search(filter.q(), null, "x.code", "x.name")
            .equal("x.status", filter.status(), "ACTIVE", "INACTIVE");
    var found = searches.page(SupplierProduct.class, spec, page);
    var urls =
        storage.presignInlineImages(
            found.getContent().stream().map(SupplierProduct::getImageFileId).toList(),
            Duration.ofMinutes(15));
    return PageResponse.from(
        found.map(
            p ->
                SupplierView.from(
                    p, p.getImageFileId() == null ? null : urls.get(p.getImageFileId()))));
  }

  @Transactional
  public SupplierView createSupplier(UUID company, SupplierCreate input) {
    companies.lockActiveCompany(company);
    if (input.imageFileId() != null)
      storage.requireAvailableFile(input.imageFileId(), company, "image/");
    var p =
        suppliers.saveAndFlush(
            new SupplierProduct(
                company,
                code(input.code()),
                text(input.name()),
                input.description(),
                input.imageFileId()));
    audit(company, null, "SUPPLIER_PRODUCT_CREATED", p.getId());
    return SupplierView.from(
        p, storage.presignInlineImage(p.getImageFileId(), Duration.ofMinutes(15)));
  }

  @Transactional
  public SupplierView updateSupplier(UUID company, UUID id, SupplierUpdate input) {
    companies.lockActiveCompany(company);
    var p =
        suppliers.findByIdAndCompanyId(id, company).orElseThrow(() -> missing("Supplier product"));
    String old = p.getName();
    UUID oldImage = p.getImageFileId();
    boolean clearImage = Boolean.TRUE.equals(input.clearImage());
    boolean updateImage = clearImage || input.imageFileId() != null;
    UUID nextImage = null;
    if (!clearImage && input.imageFileId() != null) {
      if (!input.imageFileId().equals(oldImage))
        storage.requireAvailableFile(input.imageFileId(), company, "image/");
      nextImage = input.imageFileId();
    }
    p.update(
        input.code() == null ? null : code(input.code()),
        input.name() == null ? null : text(input.name()),
        input.description(),
        input.status(),
        updateImage,
        nextImage);
    if (!old.equals(p.getName()))
      outbox.enqueue(
          "SUPPLIER_PRODUCT",
          id,
          "domain.events",
          "SUPPLIER_PRODUCT_RENAMED",
          Map.of("companyId", company, "name", p.getName()));
    if (!Objects.equals(oldImage, p.getImageFileId()))
      outbox.enqueue(
          "SUPPLIER_PRODUCT",
          id,
          "domain.events",
          "SUPPLIER_PRODUCT_IMAGE_CHANGED",
          Map.of("companyId", company));
    audit(company, null, "SUPPLIER_PRODUCT_UPDATED", id);
    return SupplierView.from(
        p, storage.presignInlineImage(p.getImageFileId(), Duration.ofMinutes(15)));
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<WorkspaceView> products(
      UUID workspace, SearchFilters.Basic filter, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    var spec =
        new SearchQuery(" from workspace_products x", "x", "x.created_at desc,x.id desc")
            .and("x.workspace_id=:scope", "scope", workspace)
            .search(filter.q(), null, "x.code", "x.name")
            .equal("x.status", filter.status(), "ACTIVE", "INACTIVE");
    var found = searches.page(WorkspaceProduct.class, spec, page);
    var urls =
        storage.presignInlineImages(
            found.getContent().stream().map(WorkspaceProduct::getImageFileId).toList(),
            Duration.ofMinutes(15));
    return PageResponse.from(
        found.map(
            p -> view(p, p.getImageFileId() == null ? null : urls.get(p.getImageFileId()))));
  }

  @Transactional
  public WorkspaceView createProduct(UUID workspace, WorkspaceCreate input) {
    workspaces.lockForAccess(workspace);
    catalog.lockUnitForUse(input.unitId());
    UUID actorCompany = authz.company().companyId();
    if (input.imageFileId() != null)
      storage.requireAvailableFile(input.imageFileId(), actorCompany, "image/");
    var p =
        products.saveAndFlush(
            new WorkspaceProduct(
                workspace,
                code(input.code()),
                text(input.name()),
                input.unitId(),
                spec(input.specification()),
                input.imageFileId()));
    audit(actorCompany, workspace, "WORKSPACE_PRODUCT_CREATED", p.getId());
    return view(p, storage.presignInlineImage(p.getImageFileId(), Duration.ofMinutes(15)));
  }

  @Transactional
  public WorkspaceView updateProduct(UUID workspace, UUID id, WorkspaceUpdate input) {
    workspaces.lockForAccess(workspace);
    var p =
        products
            .findByIdAndWorkspaceId(id, workspace)
            .orElseThrow(() -> missing("Workspace product"));
    if (input.unitId() != null && !input.unitId().equals(p.getUnitId())) {
      if (usage.productOrdered(id))
        throw new BusinessRuleException("Unit cannot change after orders reference this product.");
      catalog.lockUnitForUse(input.unitId());
    }
    UUID actorCompany = authz.company().companyId();
    String old = p.getName();
    UUID oldImage = p.getImageFileId();
    boolean clearImage = Boolean.TRUE.equals(input.clearImage());
    boolean updateImage = clearImage || input.imageFileId() != null;
    UUID nextImage = null;
    if (!clearImage && input.imageFileId() != null) {
      if (!input.imageFileId().equals(oldImage))
        storage.requireAvailableFile(input.imageFileId(), actorCompany, "image/");
      nextImage = input.imageFileId();
    }
    p.update(
        input.code() == null ? null : code(input.code()),
        input.name() == null ? null : text(input.name()),
        input.unitId(),
        input.specification() == null ? null : spec(input.specification()),
        input.status(),
        updateImage,
        nextImage);
    if (!old.equals(p.getName()))
      outbox.enqueue(
          "WORKSPACE_PRODUCT",
          id,
          "domain.events",
          "WORKSPACE_PRODUCT_RENAMED",
          Map.of("workspaceId", workspace, "name", p.getName()));
    if (!Objects.equals(oldImage, p.getImageFileId()))
      outbox.enqueue(
          "WORKSPACE_PRODUCT",
          id,
          "domain.events",
          "WORKSPACE_PRODUCT_IMAGE_CHANGED",
          Map.of("workspaceId", workspace));
    audit(actorCompany, workspace, "WORKSPACE_PRODUCT_UPDATED", id);
    return view(p, storage.presignInlineImage(p.getImageFileId(), Duration.ofMinutes(15)));
  }

  private WorkspaceView view(WorkspaceProduct p, String imageUrl) {
    return new WorkspaceView(
        p.getId(),
        p.getWorkspaceId(),
        p.getCode(),
        p.getName(),
        p.getUnitId(),
        json.readTree(p.getSpecification()),
        p.getStatus().name(),
        p.getVersion(),
        p.getImageFileId(),
        imageUrl);
  }

  private String spec(JsonNode node) {
    if (node == null || node.isNull()) return "{}";
    String result = json.writeValueAsString(node);
    if (!node.isObject() || result.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 64000)
      throw new BusinessRuleException("Specification must be a JSON object up to 64 KB.");
    return result;
  }

  private String code(String value) {
    return text(value).toUpperCase(Locale.ROOT);
  }

  private String text(String value) {
    String s = value.trim();
    if (s.isBlank()) throw new BusinessRuleException("Text must not be blank.");
    return s;
  }

  private ResourceNotFoundException missing(String type) {
    return new ResourceNotFoundException(type + " was not found in this scope.");
  }

  private void audit(UUID company, UUID workspace, String action, UUID id) {
    audit.record(actors.current().userId(), company, workspace, action, "PRODUCT", id, Map.of());
  }
}
