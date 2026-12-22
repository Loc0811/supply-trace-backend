package com.supplytrace.modules.catalog.infrastructure;

import com.supplytrace.modules.catalog.domain.WorkspaceProduct;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkspaceProductRepository extends JpaRepository<WorkspaceProduct, UUID> {
  Page<WorkspaceProduct> findByWorkspaceId(UUID workspaceId, Pageable page);

  Optional<WorkspaceProduct> findByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
