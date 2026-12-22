package com.supplytrace.modules.trace.api;

import com.supplytrace.modules.trace.api.TraceDtos.PublicView;
import com.supplytrace.modules.trace.application.*;
import io.swagger.v3.oas.annotations.tags.Tag;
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

  @GetMapping(value = "/{token}/qr", produces = MediaType.IMAGE_PNG_VALUE)
  public ResponseEntity<byte[]> image(@PathVariable String token) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.IMAGE_PNG)
        .body(qr.png(token));
  }
}
