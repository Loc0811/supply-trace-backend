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
          Map.entry("COMPANY_JOIN_REQUESTED", "Có yêu cầu gia nhập công ty mới"),
          Map.entry("COMPANY_JOIN_REJECTED", "Yêu cầu gia nhập công ty bị từ chối"),
          Map.entry("COMPANY_MEMBER_JOINED", "Có thành viên mới"),
          Map.entry("COMPANY_OWNERSHIP_TRANSFER_REQUESTED", "Có yêu cầu chuyển quyền sở hữu công ty"),
          Map.entry("COMPANY_OWNERSHIP_TRANSFER_CANCELLED", "Yêu cầu chuyển quyền sở hữu đã hủy"),
          Map.entry("COMPANY_OWNERSHIP_TRANSFER_REJECTED", "Yêu cầu chuyển quyền sở hữu bị từ chối"),
          Map.entry("COMPANY_OWNERSHIP_TRANSFERRED", "Đã chuyển quyền sở hữu công ty"),
          Map.entry("WORKSPACE_JOIN_REQUESTED", "Có yêu cầu tham gia không gian mới"),
          Map.entry("WORKSPACE_JOIN_APPROVED", "Đã được duyệt tham gia không gian"),
          Map.entry("WORKSPACE_JOIN_REJECTED", "Yêu cầu tham gia không gian bị từ chối"),
          Map.entry("MAPPING_REQUESTED", "Có đề xuất liên kết sản phẩm mới"),
          Map.entry("MAPPING_APPROVED", "Đã duyệt liên kết sản phẩm"),
          Map.entry("MAPPING_REJECTED", "Đề xuất liên kết sản phẩm bị từ chối"),
          Map.entry("MAPPING_DISABLED", "Đã ngừng liên kết sản phẩm"),
          Map.entry("SUPPLY_INVITATION_SENT", "Có lời mời cung cấp mới"),
          Map.entry("SUPPLY_INVITATION_CANCELLED", "Lời mời cung cấp đã bị hủy"),
          Map.entry("SUPPLY_INVITATION_REJECTED", "Nhà cung cấp đã từ chối lời mời"),
          Map.entry("SUPPLY_ORDER_PUBLISHED", "Có đơn cung cấp mở thầu mới"),
          Map.entry("SUPPLY_ORDER_BIDDING_OPENED", "Đơn cung cấp đã mở thầu"),
          Map.entry("SUPPLY_BID_SUBMITTED", "Có giá cung cấp mới"),
          Map.entry("SUPPLY_ORDER_AWARDED", "Đã chọn nhà cung cấp"),
          Map.entry("SUPPLY_AWARD_REVOKED", "Đã thu hồi lựa chọn cung cấp"),
          Map.entry("TRANSPORT_INVITED", "Có lời mời vận chuyển mới"),
          Map.entry("TRANSPORT_INVITATION_CANCELLED", "Lời mời vận chuyển đã bị hủy"),
          Map.entry("TRANSPORT_INVITATION_REJECTED", "Nhà xe đã từ chối lời mời"),
          Map.entry("TRANSPORT_BID_SUBMITTED", "Có báo giá vận chuyển mới"),
          Map.entry("TRANSPORT_AWARDED", "Đã chọn đơn vị vận chuyển"),
          Map.entry("TRANSPORT_AWARD_REVOKED", "Đã thu hồi nhà xe"),
          Map.entry("TRIP_ASSIGNED", "Bạn được phân công chuyến xe mới"),
          Map.entry("TRIP_STARTED", "Chuyến xe đã xuất phát"),
          Map.entry("TRIP_STOP_ARRIVED", "Xe đã tới điểm giao"),
          Map.entry("GOODS_RECEIVED", "Đã xác nhận nhận hàng"),
          Map.entry("CERTIFICATE_SUBMITTED", "Có chứng nhận chờ xét duyệt"),
          Map.entry("CERTIFICATE_APPROVED", "Chứng nhận đã được phê duyệt"),
          Map.entry("CERTIFICATE_REJECTED", "Chứng nhận bị từ chối"),
          Map.entry("CERTIFICATE_REVOKED", "Chứng nhận đã bị thu hồi"),
          Map.entry("JOURNAL_SUBMITTED", "Có nhật ký sản xuất chờ duyệt"),
          Map.entry("JOURNAL_APPROVED", "Nhật ký sản xuất đã được duyệt"),
          Map.entry("JOURNAL_REJECTED", "Nhật ký sản xuất bị trả lại"),
          Map.entry("AI_EXTRACTION_COMPLETED", "Đã đọc xong chứng nhận"),
          Map.entry("AI_EXTRACTION_FAILED", "Chưa thể đọc chứng nhận"));

  @Transactional
  public List<Delivery> handle(DomainEvent e) {
    if ("SUPPLY_ORDER_PUBLISHED".equals(e.type()) && !"BIDDING".equals(e.text("selectionMethod")))
      return List.of();
    if (!TITLES.containsKey(e.type()) || !processed.claim("notification-worker", e.id()))
      return List.of();
    List<Delivery> deliveries = new ArrayList<>();
    String type = e.type();
    String target =
        type.startsWith("AI_")
            ? "EXTRACTION_JOB"
            : type.startsWith("CERTIFICATE_")
                ? "CERTIFICATE"
                : type.startsWith("JOURNAL_")
                    ? "JOURNAL"
                    : type.startsWith("MAPPING_")
                        ? "PRODUCT_MAPPING"
                        : type.startsWith("SUPPLY_")
                            ? "SUPPLY_ORDER"
                            : type.startsWith("COMPANY_")
                                ? "COMPANY"
                                : type.startsWith("WORKSPACE_")
                                    ? "WORKSPACE"
                                    : type.equals("GOODS_RECEIVED")
                                        ? "GOODS_RECEIPT"
                                        : type.equals("TRANSPORT_INVITED")
                                                || type.equals("TRANSPORT_INVITATION_CANCELLED")
                                            ? "TRANSPORT_MARKET"
                                            : "TRIP";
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
