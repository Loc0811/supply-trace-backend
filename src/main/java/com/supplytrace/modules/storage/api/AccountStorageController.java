package com.supplytrace.modules.storage.api;

import com.supplytrace.modules.storage.api.StorageDtos.*;
import com.supplytrace.modules.storage.application.StorageService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/account/files")
@Tag(name = "Storage")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AccountStorageController {
  private final StorageService storage;

  @PostMapping("/presign-upload")
  @ResponseStatus(HttpStatus.CREATED)
  public Upload upload(@Valid @RequestBody UploadRequest input) {
    return storage.presignPersonalImage(input);
  }

  @PostMapping("/{fileId}/verify")
  public FileView verify(@PathVariable UUID fileId) {
    return storage.verifyPersonal(fileId);
  }
}
