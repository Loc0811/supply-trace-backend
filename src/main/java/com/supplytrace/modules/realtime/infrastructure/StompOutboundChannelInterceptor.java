package com.supplytrace.modules.realtime.infrastructure;

import lombok.RequiredArgsConstructor;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.*;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StompOutboundChannelInterceptor implements ChannelInterceptor {
  private final WebSocketSessionRegistry registry;
  private final WebSocketAuthorization authorization;

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    var a = StompHeaderAccessor.wrap(message);
    if (a.getCommand() != StompCommand.MESSAGE
        && a.getMessageType() != org.springframework.messaging.simp.SimpMessageType.MESSAGE)
      return message;
    String session = a.getSessionId();
    var c = registry.connection(session);
    if (c == null) return null;
    String destination = registry.subscription(session, a.getSubscriptionId());
    boolean terminal = Boolean.TRUE.equals(message.getHeaders().get("trackingEnded"));
    try {
      if (!authorization.cachedLive(c.actor(), c.expires())) {
        registry.disconnect(session);
        return null;
      }
      if (!authorization.cachedDestination(c.actor(), destination, terminal)) {
        if (!terminal && authorization.destination(c.actor(), destination, true)) return null;
        registry.disconnect(session);
        return null;
      }
      return message;
    } catch (RuntimeException ex) {
      registry.disconnect(session);
      return null;
    }
  }
}
