package com.supplytrace.modules.trace.api;

import com.supplytrace.modules.trace.api.TraceDtos.PublicView;
import com.supplytrace.modules.trace.application.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/public/trace")
@Tag(name = "Public Trace")
@RequiredArgsConstructor
public class PublicTraceController {
  private final PublicTraceReadService traces;
  private final QrCodeService qr;

  @GetMapping("/{token}")
  public ResponseEntity<PublicView> get(@PathVariable String token) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(traces.read(token));
  }

  @GetMapping(
      value = "/{token}/certificates/{certificateId}/pdf",
      produces = MediaType.APPLICATION_PDF_VALUE)
  public ResponseEntity<byte[]> certificatePdf(
      @PathVariable String token, @PathVariable UUID certificateId) {
    var pdf = traces.certificatePdf(token, certificateId);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.APPLICATION_PDF)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline()
                .filename(pdf.filename(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .header("X-Content-Type-Options", "nosniff")
        .body(pdf.bytes());
  }

  @GetMapping("/{token}/product-image")
  public ResponseEntity<byte[]> productImage(@PathVariable String token) {
    var image = traces.productImage(token);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.parseMediaType(image.contentType()))
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().build().toString())
        .header("X-Content-Type-Options", "nosniff")
        .body(image.bytes());
  }

  @GetMapping(value = "/{token}/qr", produces = MediaType.IMAGE_PNG_VALUE)
  public ResponseEntity<byte[]> image(@PathVariable String token) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.IMAGE_PNG)
        .body(qr.png(token));
  }
}
