package com.supplytrace.modules.realtime.infrastructure;

import com.supplytrace.modules.realtime.domain.Notification;
import jakarta.persistence.LockModeType;
import java.time.*;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
  @Query(
      "select n from Notification n where n.userId=:user and (:unread=false or n.readAt is null)")
  Page<Notification> list(@Param("user") UUID user, @Param("unread") boolean unread, Pageable page);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

  @Modifying
  @Query("update Notification n set n.readAt=:now where n.userId=:user and n.readAt is null")
  int readAll(@Param("user") UUID user, @Param("now") Instant now);
}
