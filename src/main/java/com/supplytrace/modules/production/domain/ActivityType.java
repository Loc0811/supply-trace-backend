package com.supplytrace.modules.production.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "activity_types")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ActivityType {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "company_id")
  private UUID companyId;

  @Column(name = "code")
  private String code;

  @Column(name = "name")
  private String name;

  @Column(name = "status")
  private String status;

  public ActivityType(UUID company, String code, String name) {
    id = UUID.randomUUID();
    companyId = company;
    this.code = code;
    this.name = name;
    status = "ACTIVE";
  }

  public void update(String name, String status) {
    if (name != null) this.name = name;
    if (status != null) this.status = status;
  }
}
