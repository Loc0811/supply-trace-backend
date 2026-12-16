package com.supplytrace.modules.access.application;

import com.supplytrace.modules.access.infrastructure.SystemRoleRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class AdminRoleService {
  private final SystemRoleRepository roles;

  @Transactional(propagation = Propagation.MANDATORY)
  public void grantToNewUser(UUID user) {
    roles.grantAdmin(user);
  }
}
