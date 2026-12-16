package com.supplytrace.modules.access.infrastructure;

import com.supplytrace.modules.access.domain.WorkspaceRole;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkspaceRoleRepository extends JpaRepository<WorkspaceRole, UUID> {}
