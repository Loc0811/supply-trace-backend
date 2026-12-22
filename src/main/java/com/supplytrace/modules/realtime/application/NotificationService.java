package com.supplytrace.modules.realtime.application;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.realtime.api.NotificationDtos.*;
import com.supplytrace.modules.realtime.domain.Notification;
import com.supplytrace.modules.realtime.infrastructure.*;
import com.supplytrace.shared.events.*;
import com.supplytrace.shared.exception.ResourceNotFoundException;
import com.supplytrace.shared.web.PageResponse;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationService {
  private final NotificationRepository notifications;
  private final NotificationQueries queries;
  private final NotificationRecipients recipients;
  private final ProcessedEventStore processed;
  private final CurrentActorProvider actors;
  private static final Map<String, String> TITLES =
      Map.ofEntries(
          Map.entry("COMPANY_MEMBER_JOINED", "Có thành viên mới"),
          Map.entry("SUPPLY_BID_SUBMITTED", "Có giá cung cấp mới"),
          Map.entry("SUPPLY_ORDER_AWARDED", "Đã chọn nhà cung cấp"),
          Map.entry("SUPPLY_AWARD_REVOKED", "Đã thu hồi lựa chọn cung cấp"),
          Map.entry("TRANSPORT_AWARDED", "Đã chọn đơn vị vận chuyển"),
          Map.entry("TRANSPORT_AWARD_REVOKED", "Đã thu hồi nhà xe"),
          Map.entry("TRIP_STARTED", "Chuyến xe đã xuất phát"),
          Map.entry("TRIP_STOP_ARRIVED", "Xe đã tới điểm giao"),
          Map.entry("GOODS_RECEIVED", "Đã xác nhận nhận hàng"),
          Map.entry("AI_EXTRACTION_COMPLETED", "Đã đọc xong chứng nhận"),
          Map.entry("AI_EXTRACTION_FAILED", "Chưa thể đọc chứng nhận"));

  @Transactional
  public List<Delivery> handle(DomainEvent e) {
    if (!TITLES.containsKey(e.type()) || !processed.claim("notification-worker", e.id()))
      return List.of();
    List<Delivery> deliveries = new ArrayList<>();
    String target =
        e.type().startsWith("AI_")
            ? "EXTRACTION_JOB"
            : e.type().startsWith("SUPPLY_")
                ? "SUPPLY_ORDER"
                : e.type().equals("COMPANY_MEMBER_JOINED")
                    ? "COMPANY"
                    : e.type().equals("GOODS_RECEIVED") ? "GOODS_RECEIPT" : "TRIP";
    for (UUID user : recipients.users(e)) {
      UUID id = UUID.randomUUID();
      Instant now = Instant.now();
      String title = TITLES.get(e.type());
      if (queries.insert(id, user, e.id(), e.type(), title, target, e.aggregateId(), now))
        deliveries.add(
            new Delivery(
                user,
                new View(
                    id,
                    e.id(),
                    e.type(),
                    title,
                    "Thông tin nghiệp vụ đã được cập nhật. Mở bản ghi để xem theo quyền hiện tại.",
                    target,
                    e.aggregateId(),
                    now,
                    null)));
    }
    return deliveries;
  }

  @Transactional(readOnly = true)
  public PageResponse<View> list(boolean unread, Pageable page) {
    return PageResponse.from(
        notifications
            .list(
                actors.current().userId(),
                unread,
                PageRequest.of(
                    page.getPageNumber(),
                    page.getPageSize(),
                    Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
            .map(this::view));
  }

  @Transactional
  public View read(UUID id) {
    var n =
        notifications
            .findByIdAndUserId(id, actors.current().userId())
            .orElseThrow(() -> new ResourceNotFoundException("Notification was not found."));
    n.read(Instant.now());
    return view(n);
  }

  @Transactional
  public void readAll() {
    notifications.readAll(actors.current().userId(), Instant.now());
  }

  private View view(Notification n) {
    return new View(
        n.getId(),
        n.getSourceEventId(),
        n.getType(),
        n.getTitle(),
        n.getBody(),
        n.getTargetType(),
        n.getTargetId(),
        n.getCreatedAt(),
        n.getReadAt());
  }
}
