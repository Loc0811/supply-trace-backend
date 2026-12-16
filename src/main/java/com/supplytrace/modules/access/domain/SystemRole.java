package com.supplytrace.modules.access.domain;

import jakarta.persistence.*;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "system_roles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SystemRole {
  @Id private UUID id;
  private String code;
  private String name;
  private String status;
}
