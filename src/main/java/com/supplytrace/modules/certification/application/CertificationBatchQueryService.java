package com.supplytrace.modules.certification.application;

import com.supplytrace.modules.certification.infrastructure.BatchCertificateEligibilityRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class CertificationBatchQueryService {
  private final BatchCertificateEligibilityRepository certificates;

  @Transactional(propagation = Propagation.MANDATORY)
  public void requireEligibleRevision(UUID revision, UUID company) {
    certificates.requireEligible(revision, company);
  }
}
