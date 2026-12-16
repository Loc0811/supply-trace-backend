package com.supplytrace.modules.access.domain;

import jakarta.persistence.*;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "workspace_roles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkspaceRole extends Role {
  private UUID workspaceCompanyId;

  public WorkspaceRole(UUID participation, String name, UUID actor) {
    super(name, actor);
    workspaceCompanyId = participation;
  }
}
