package com.supplytrace.modules.storage.api;

import com.supplytrace.modules.storage.api.StorageDtos.*;
import com.supplytrace.modules.storage.application.StorageService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies/{companyId}/files")
@Tag(name = "Storage")
@RequiredArgsConstructor
@PreAuthorize("@authz.isCompanyMember(#companyId)")
public class StorageController {
  private final StorageService storage;

  @PostMapping("/presign-upload")
  @ResponseStatus(HttpStatus.CREATED)
  public Upload upload(@PathVariable UUID companyId, @Valid @RequestBody UploadRequest input) {
    return storage.presign(companyId, input);
  }

  @PostMapping("/{fileId}/verify")
  public FileView verify(@PathVariable UUID companyId, @PathVariable UUID fileId) {
    return storage.verify(companyId, fileId);
  }

  @GetMapping("/{fileId}/download-url")
  public Download download(
      @PathVariable UUID companyId,
      @PathVariable UUID fileId,
      @RequestParam(defaultValue = "attachment") String disposition) {
    return storage.download(companyId, fileId, disposition);
  }
}
