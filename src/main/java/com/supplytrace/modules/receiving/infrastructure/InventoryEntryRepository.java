package com.supplytrace.modules.receiving.infrastructure;

import com.supplytrace.modules.receiving.domain.InventoryEntry;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface InventoryEntryRepository extends JpaRepository<InventoryEntry, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from InventoryEntry e where e.id=:id")
  Optional<InventoryEntry> lock(@Param("id") UUID id);

  Page<InventoryEntry> findByWorkspaceId(UUID workspace, Pageable page);
}
