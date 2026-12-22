package com.supplytrace.modules.realtime.infrastructure;

import com.supplytrace.modules.access.application.TripAccessEvaluator;
import com.supplytrace.modules.identity.domain.ActorPrincipal;
import com.supplytrace.modules.identity.infrastructure.AuthSessionRepository;
import com.supplytrace.shared.security.ActorExecution;
import java.time.*;
import java.util.*;
import java.util.regex.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WebSocketAuthorization {
  private final AuthSessionRepository sessions;
  private final TripAccessEvaluator trips;
  private final JdbcTemplate jdbc;
  private static final Pattern OPS = Pattern.compile("/topic/trips/([0-9a-fA-F-]{36})/ops"),
      WORKSPACE = Pattern.compile("/topic/trips/([0-9a-fA-F-]{36})/workspace/([0-9a-fA-F-]{36})");

  private record Cached(boolean value, long until, long generation) {}

  private final java.util.concurrent.ConcurrentHashMap<String, Cached> cache =
      new java.util.concurrent.ConcurrentHashMap<>();
  private final java.util.concurrent.atomic.AtomicLong generation =
      new java.util.concurrent.atomic.AtomicLong();

  public void invalidate() {
    generation.incrementAndGet();
    cache.clear();
  }

  private boolean cached(String key, java.util.function.BooleanSupplier load) {
    long epoch = generation.get(), now = System.nanoTime();
    var old = cache.get(key);
    if (old != null && old.generation() == epoch && old.until() > now) return old.value();
    boolean value = load.getAsBoolean();
    if (cache.size() > 10000) cache.clear();
    if (epoch == generation.get())
      cache.put(
          key, new Cached(value, now + java.util.concurrent.TimeUnit.SECONDS.toNanos(5), epoch));
    return value;
  }

  public boolean cachedLive(ActorPrincipal a, Instant expires) {
    return expires != null
        && expires.isAfter(Instant.now())
        && cached("live:" + a.userId() + ":" + a.sessionId(), () -> live(a, expires));
  }

  public boolean cachedDestination(ActorPrincipal a, String destination, boolean terminal) {
    return cached(
        "dest:" + a.userId() + ":" + a.sessionId() + ":" + destination + ":" + terminal,
        () -> destination(a, destination, terminal));
  }

  public boolean live(ActorPrincipal actor, Instant expires) {
    return expires != null
        && expires.isAfter(Instant.now())
        && sessions.valid(actor.userId(), actor.sessionId())
        && !Boolean.TRUE.equals(
            jdbc.queryForObject(
                "select exists(select 1 from company_memberships m join companies c on"
                    + " c.id=m.company_id where m.user_id=? and m.left_at is null and"
                    + " (m.status<>'ACTIVE' or c.status<>'ACTIVE'))",
                Boolean.class,
                actor.userId()));
  }

  public boolean destination(ActorPrincipal actor, String destination, boolean terminal) {
    try {
      return ActorExecution.as(
          actor,
          () -> {
            if ("/user/queue/notifications".equals(destination)) return true;
            if (destination == null) return false;
            var ops = OPS.matcher(destination);
            if (ops.matches()) return trips.canViewTripAsParticipant(UUID.fromString(ops.group(1)));
            var ws = WORKSPACE.matcher(destination);
            return ws.matches()
                && (terminal
                    ? trips.canViewTripForWorkspace(
                        UUID.fromString(ws.group(1)), UUID.fromString(ws.group(2)))
                    : trips.canViewPositionForWorkspace(
                        UUID.fromString(ws.group(1)), UUID.fromString(ws.group(2))));
          });
    } catch (org.springframework.security.core.AuthenticationException
        | org.springframework.security.access.AccessDeniedException
        | IllegalArgumentException ex) {
      return false;
    }
  }
}
