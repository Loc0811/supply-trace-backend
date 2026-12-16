package com.supplytrace.modules.access.domain;

import java.util.UUID;

public record CompanyActor(UUID companyId, UUID membershipId, boolean owner) {}
