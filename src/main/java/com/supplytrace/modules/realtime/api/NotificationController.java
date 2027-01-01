package com.supplytrace.modules.realtime.api;

import com.supplytrace.modules.realtime.api.NotificationDtos.View;
import com.supplytrace.modules.realtime.application.NotificationService;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("isAuthenticated()")
@Tag(name = "Notifications")
@RequiredArgsConstructor
public class NotificationController {
  private final NotificationService service;

  @GetMapping("/feed")
  public com.supplytrace.modules.realtime.api.NotificationDtos.Feed feed(
      @RequestParam(defaultValue = "false") boolean unreadOnly,
      @RequestParam(defaultValue = "10") int limit,
      @RequestParam(required = false) String cursor) {
    return service.feed(unreadOnly, limit, cursor);
  }

  @GetMapping
  public PageResponse<View> list(
      @RequestParam(defaultValue = "false") boolean unreadOnly, Pageable page) {
    return service.list(unreadOnly, page);
  }

  @PostMapping("/{id}/read")
  public View read(@PathVariable UUID id) {
    return service.read(id);
  }

  @PostMapping("/read-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void readAll() {
    service.readAll();
  }
}
