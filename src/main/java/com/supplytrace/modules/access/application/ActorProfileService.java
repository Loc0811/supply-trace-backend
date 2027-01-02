package com.supplytrace.modules.access.application;

import com.supplytrace.modules.access.infrastructure.AccessQueryRepository;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ActorProfileService {
  private final AccessQueryRepository queries;
  private final CurrentActorProvider actors;

  public Map<String, Object> context() {
    var actor = actors.current();
    var result = new LinkedHashMap<String, Object>();
    result.put("systemRoles", queries.systemRoles(actor.userId()));
    var company = queries.currentCompany(actor.userId());
    result.put("company", company.orElse(null));
    result.put("bundles", company.map(c -> queries.bundles(c.companyId())).orElse(List.of()));
    List<String> companyPermissions =
        company
            .map(c -> queries.companyPermissions(actor.userId(), c.companyId()))
            .orElse(List.of());
    result.put("companyPermissions", companyPermissions);
    List<Map<String, Object>> workspaces = List.of();
    if (company.isPresent()) {
      UUID companyId = company.get().companyId();
      boolean canManagePeople = companyPermissions.contains("COMPANY:workspace.join");
      Map<UUID, List<String>> wsPerms =
          queries.workspacePermissionsByWorkspace(actor.userId(), companyId);
      workspaces =
          queries.workspaceSummary(actor.userId(), companyId, canManagePeople).stream()
              .map(
                  row -> {
                    Map<String, Object> copy = new LinkedHashMap<>(row);
                    copy.put("permissions", wsPerms.getOrDefault((UUID) row.get("id"), List.of()));
                    return copy;
                  })
              .toList();
    }
    result.put("workspaces", workspaces);
    return result;
  }
}
