package com.supplytrace.modules.certification.api;

import com.supplytrace.modules.certification.api.ExtractionDtos.*;
import com.supplytrace.modules.certification.application.ExtractionJobService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies/{companyId}/certificates/extract-jobs")
@Tag(name = "Certification")
@RequiredArgsConstructor
@PreAuthorize("@authz.canCompany(#companyId,'COMPANY:certificate.submit')")
public class ExtractionController {
  private final ExtractionJobService jobs;

  @PostMapping
  @ResponseStatus(HttpStatus.ACCEPTED)
  public JobView create(@PathVariable UUID companyId, @Valid @RequestBody Request input) {
    return jobs.create(companyId, input);
  }

  @GetMapping("/{jobId}")
  public JobView get(@PathVariable UUID companyId, @PathVariable UUID jobId) {
    return jobs.get(companyId, jobId);
  }
}
