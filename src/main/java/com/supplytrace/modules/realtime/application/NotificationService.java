package com.supplytrace.modules.realtime.application;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.realtime.api.NotificationDtos.*;
import com.supplytrace.modules.realtime.domain.Notification;
import com.supplytrace.modules.realtime.infrastructure.*;
import com.supplytrace.shared.events.*;
import com.supplytrace.shared.exception.ResourceNotFoundException;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.NotificationCursor;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationService {
  private final SearchQueryRepository searches;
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

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<View> list(boolean unread, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    return PageResponse.from(
        notifications.list(actors.current().userId(), unread, page).map(this::view));
  }

  @Transactional(readOnly = true, timeout = 5)
  public Feed feed(boolean unreadOnly, int limit, String rawCursor) {
    if (limit < 1 || limit > 50)
      throw new com.supplytrace.shared.exception.BadRequestException("Invalid limit.");
    var cursor = NotificationCursor.decode(rawCursor);
    var spec =
        new SearchQuery(" from notifications n", "n", "n.created_at desc,n.id desc")
            .and("n.user_id=:user", "user", actors.current().userId());
    if (unreadOnly) spec.and("n.read_at is null");
    if (cursor != null)
      spec.and(
              "n.created_at<:time or (n.created_at=:time and n.id<:cursorId)",
              "time",
              cursor.time())
          .param("cursorId", cursor.id());
    var rows = searches.window(Notification.class, spec, limit + 1);
    boolean hasMore = rows.size() > limit;
    var items = rows.stream().limit(limit).map(this::view).toList();
    String next =
        hasMore
            ? new NotificationCursor(items.getLast().createdAt(), items.getLast().id()).encode()
            : null;
    return new Feed(items, next, hasMore);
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
