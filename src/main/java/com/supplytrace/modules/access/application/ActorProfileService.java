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
    result.put(
        "workspaces", company.map(c -> queries.workspaceSummary(c.companyId())).orElse(List.of()));
    return result;
  }
}
