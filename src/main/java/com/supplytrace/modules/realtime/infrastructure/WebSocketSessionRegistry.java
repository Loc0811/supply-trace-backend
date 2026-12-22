package com.supplytrace.modules.realtime.infrastructure;

import com.supplytrace.modules.identity.domain.ActorPrincipal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;

@Component
@RequiredArgsConstructor
public class WebSocketSessionRegistry {
  public record Connection(ActorPrincipal actor, Instant expires) {}

  private final WebSocketAuthorization authorization;
  private final ConcurrentHashMap<String, WebSocketSession> transports = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<String, Connection> connections = new ConcurrentHashMap<>();
  private final ConcurrentHashMap<String, ConcurrentHashMap<String, String>> subscriptions =
      new ConcurrentHashMap<>();

  public void transport(WebSocketSession session) {
    transports.put(session.getId(), session);
  }

  public void authenticated(String session, ActorPrincipal actor, Instant expires) {
    if (connections.putIfAbsent(session, new Connection(actor, expires)) != null)
      throw new org.springframework.security.access.AccessDeniedException(
          "CONNECT already received.");
  }

  public Connection connection(String session) {
    return session == null ? null : connections.get(session);
  }

  public void subscribe(String session, String id, String destination) {
    if (id == null || id.isBlank() || id.length() > 100)
      throw new org.springframework.security.access.AccessDeniedException("Invalid subscription.");
    var map = subscriptions.computeIfAbsent(session, k -> new ConcurrentHashMap<>());
    if (map.size() >= 20 || map.putIfAbsent(id, destination) != null)
      throw new org.springframework.security.access.AccessDeniedException(
          "Subscription is already active or limit reached.");
  }

  public String subscription(String session, String id) {
    var map = subscriptions.get(session);
    return map == null || id == null ? null : map.get(id);
  }

  public void unsubscribe(String session, String id) {
    var map = subscriptions.get(session);
    if (map != null && id != null) map.remove(id);
  }

  public void remove(String session) {
    connections.remove(session);
    subscriptions.remove(session);
    transports.remove(session);
  }

  public void disconnect(String session) {
    var transport = transports.get(session);
    remove(session);
    if (transport != null)
      try {
        transport.close(CloseStatus.POLICY_VIOLATION);
      } catch (java.io.IOException ex) {
        /* Already closed. */
      }
  }

  public void disconnectUser(UUID user) {
    connections.forEach(
        (id, c) -> {
          if (c.actor().userId().equals(user)) disconnect(id);
        });
  }

  public void disconnectSession(UUID user, UUID sid) {
    connections.forEach(
        (id, c) -> {
          if (c.actor().userId().equals(user) && c.actor().sessionId().equals(sid)) disconnect(id);
        });
  }

  public void refreshAccess() {
    authorization.invalidate();
    sweep();
  }

  @Scheduled(fixedDelay = 20000)
  public void sweep() {
    authorization.invalidate();
    connections.forEach(
        (id, c) -> {
          try {
            if (!authorization.live(c.actor(), c.expires())) {
              disconnect(id);
              return;
            }
            var topics = subscriptions.get(id);
            if (topics != null
                && topics.values().stream()
                    .anyMatch(
                        t ->
                            !authorization.destination(c.actor(), t, false)
                                && !authorization.destination(c.actor(), t, true))) disconnect(id);
          } catch (RuntimeException ex) {
            disconnect(id);
          }
        });
  }
}
