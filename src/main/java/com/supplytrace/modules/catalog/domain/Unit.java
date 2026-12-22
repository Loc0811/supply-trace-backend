package com.supplytrace.modules.catalog.domain;

import jakarta.persistence.*;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "units")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Unit {
  @Id private UUID id;
  private String code;
  private String name;
  private boolean allowsFraction;

  @Column(name = "is_active")
  private boolean active;

  public Unit(String code, String name, boolean fraction) {
    id = UUID.randomUUID();
    this.code = code;
    this.name = name;
    allowsFraction = fraction;
    active = true;
  }

  public void update(String code, String name, Boolean fraction, Boolean active) {
    if (code != null) this.code = code;
    if (name != null) this.name = name;
    if (fraction != null) allowsFraction = fraction;
    if (active != null) this.active = active;
  }
}
