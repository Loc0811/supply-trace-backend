package com.supplytrace.modules.access.domain;

import jakarta.persistence.*;
import java.util.UUID;
import lombok.*;

@MappedSuperclass
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class Role {
  @Id protected UUID id;
  protected String name;

  @Enumerated(EnumType.STRING)
  protected RoleStatus status;

  protected UUID createdBy;

  protected Role(String name, UUID actor) {
    id = UUID.randomUUID();
    this.name = name;
    createdBy = actor;
    status = RoleStatus.ACTIVE;
  }

  public void update(String name, RoleStatus status) {
    if (name != null) this.name = name;
    if (status != null) this.status = status;
  }
}
