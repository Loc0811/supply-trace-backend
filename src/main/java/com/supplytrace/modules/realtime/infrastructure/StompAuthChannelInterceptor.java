package com.supplytrace.modules.realtime.infrastructure;

import com.supplytrace.modules.identity.domain.ActorPrincipal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {
  private final JwtDecoder decoder;
  private final WebSocketSessionRegistry registry;
  private final WebSocketAuthorization authorization;

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    var a = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (a == null) return null;
    String session = a.getSessionId();
    var command = a.getCommand();
    if (command == StompCommand.DISCONNECT) {
      registry.remove(session);
      return message;
    }
    if (command == StompCommand.CONNECT) {
      try {
        String value = a.getFirstNativeHeader("Authorization");
        if (value == null || !value.startsWith("Bearer ")) throw new IllegalArgumentException();
        var jwt = decoder.decode(value.substring(7));
        var actor =
            new ActorPrincipal(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("sid")),
                jwt.getClaimAsString("email"));
        if (!authorization.live(actor, jwt.getExpiresAt())) throw new IllegalArgumentException();
        a.setUser(new UsernamePasswordAuthenticationToken(actor, null, List.of()));
        registry.authenticated(session, actor, jwt.getExpiresAt());
        return message;
      } catch (RuntimeException ex) {
        throw denied();
      }
    }
    var connection = registry.connection(session);
    if (connection == null || !authorization.live(connection.actor(), connection.expires())) {
      registry.disconnect(session);
      throw denied();
    }
    if (command == StompCommand.SUBSCRIBE) {
      String destination = a.getDestination();
      if (!authorization.destination(connection.actor(), destination, false)) throw denied();
      registry.subscribe(session, a.getSubscriptionId(), destination);
      return message;
    }
    if (command == StompCommand.UNSUBSCRIBE) {
      registry.unsubscribe(session, a.getSubscriptionId());
      return message;
    }
    if (command == null) return message;
    throw denied();
  }

  private AccessDeniedException denied() {
    return new AccessDeniedException("STOMP authentication or destination access was denied.");
  }
}
