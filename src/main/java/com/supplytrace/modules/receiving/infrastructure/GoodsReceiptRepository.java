package com.supplytrace.modules.receiving.infrastructure;

import com.supplytrace.modules.receiving.domain.GoodsReceipt;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from GoodsReceipt e where e.id=:id")
  Optional<GoodsReceipt> lock(@Param("id") UUID id);

  boolean existsByBatchId(UUID batch);

  Optional<GoodsReceipt> findByIdAndWorkspaceId(UUID id, UUID workspace);

  Page<GoodsReceipt> findByWorkspaceId(UUID workspace, Pageable page);
}
