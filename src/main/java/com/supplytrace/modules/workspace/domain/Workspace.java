package com.supplytrace.modules.workspace.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "workspaces")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Workspace {
  @Id private UUID id;
  private UUID ownerCompanyId;
  private String name;
  private String description;

  @Enumerated(EnumType.STRING)
  private WorkspaceStatus status;

  private UUID createdBy;
  private Instant createdAt;
  private Instant updatedAt;
  @Version private Long version;

  public Workspace(UUID company, String name, String description, UUID actor) {
    id = UUID.randomUUID();
    ownerCompanyId = company;
    this.name = name;
    this.description = description;
    createdBy = actor;
    status = WorkspaceStatus.ACTIVE;
    createdAt = Instant.now();
    updatedAt = createdAt;
  }

  public void update(String name, String description) {
    if (name != null) this.name = name;
    if (description != null) this.description = description;
    updatedAt = Instant.now();
  }
}
