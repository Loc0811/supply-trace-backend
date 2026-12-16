package com.supplytrace.modules.access.domain;

import jakarta.persistence.*;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "company_roles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompanyRole extends Role {
  private UUID companyId;
  private boolean isSystemDefault;

  public CompanyRole(UUID company, String name, UUID actor) {
    super(name, actor);
    companyId = company;
  }
}
