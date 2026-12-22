package com.supplytrace.modules.storage.api;

import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;

public final class StorageDtos {
  private StorageDtos() {}

  public record UploadRequest(
      @NotBlank @Size(max = 255) String filename,
      @NotBlank @Size(max = 120) String contentType,
      @Positive long sizeBytes) {}

  public record Upload(
      UUID fileId, String uploadUrl, Instant expiresAt, Map<String, String> headers) {}

  public record Download(UUID fileId, String downloadUrl, Instant expiresAt) {}

  public record FileView(
      UUID id,
      String originalName,
      String contentType,
      long sizeBytes,
      String status,
      Instant verifiedAt) {}
}
