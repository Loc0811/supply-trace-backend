package com.supplytrace.modules.access.infrastructure;

import com.supplytrace.modules.access.domain.CompanyRole;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRoleRepository extends JpaRepository<CompanyRole, UUID> {}
