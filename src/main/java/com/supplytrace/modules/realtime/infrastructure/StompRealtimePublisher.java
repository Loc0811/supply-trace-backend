package com.supplytrace.modules.realtime.infrastructure;

import com.supplytrace.modules.realtime.application.RealtimePublisher;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.*;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StompRealtimePublisher implements RealtimePublisher {
  private final SimpMessagingTemplate messaging;
  private final WebSocketSessionRegistry registry;

  @Override
  public void publishToTopic(String destination, Object payload) {
    if (payload instanceof Map<?, ?> map && "STOP_TRACKING_ENDED".equals(map.get("type"))) {
      var headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
      headers.setHeader("trackingEnded", true);
      headers.setLeaveMutable(true);
      messaging.convertAndSend(destination, payload, headers.getMessageHeaders());
    } else messaging.convertAndSend(destination, payload);
  }

  @Override
  public void sendToUser(UUID user, Object payload) {
    messaging.convertAndSendToUser(user.toString(), "/queue/notifications", payload);
  }

  @Override
  public void disconnectSession(UUID user, UUID session) {
    registry.disconnectSession(user, session);
  }

  @Override
  public void refreshAccess() {
    registry.refreshAccess();
  }

  @Override
  public void disconnectUserSessions(UUID user) {
    registry.disconnectUser(user);
  }
}
