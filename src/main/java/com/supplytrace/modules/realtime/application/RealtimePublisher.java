package com.supplytrace.modules.realtime.application;

import java.util.*;

/**
 * Single-node transport behind an interface; a future Redis fanout can implement the same contract.
 */
public interface RealtimePublisher {
  void publishToTopic(String destination, Object payload);

  void sendToUser(UUID user, Object payload);

  void disconnectUserSessions(UUID user);

  void disconnectSession(UUID user, UUID session);

  void refreshAccess();
}
