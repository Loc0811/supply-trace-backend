package com.supplytrace.modules.access.infrastructure;

import com.supplytrace.modules.access.domain.SystemRole;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SystemRoleRepository extends JpaRepository<SystemRole, UUID> {
  @Modifying
  @Query(
      value =
          "insert into user_system_roles(user_id,role_id) select :user,id from system_roles where"
              + " code='SYSTEM_ADMIN' on conflict do nothing",
      nativeQuery = true)
  int grantAdmin(@Param("user") UUID user);
}
