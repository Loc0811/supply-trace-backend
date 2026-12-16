package com.supplytrace.modules.workspace.infrastructure;

import com.supplytrace.modules.workspace.domain.Workspace;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface WorkspaceRepository extends JpaRepository<Workspace, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select w from Workspace w where w.id=:id")
  Optional<Workspace> lockById(@Param("id") UUID id);
}
