package com.supplytrace.modules.realtime.application;

import com.supplytrace.modules.realtime.infrastructure.NotificationQueries;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.*;

@Service
@RequiredArgsConstructor
public class ConnectionRevocations {
  private final RealtimePublisher publisher;
  private final NotificationQueries queries;

  @Transactional(propagation = Propagation.MANDATORY)
  public void session(UUID user, UUID sid) {
    after(() -> publisher.disconnectSession(user, sid));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void changed() {
    after(publisher::refreshAccess);
  }

  private void after(Runnable action) {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            action.run();
          }
        });
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void user(UUID user) {
    if (user == null) return;
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            publisher.disconnectUserSessions(user);
          }
        });
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void company(UUID company) {
    queries.affectedCompanyUsers(company).forEach(this::user);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void companyMember(UUID membership) {
    user(queries.companyMemberUser(membership));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void participation(UUID participation) {
    queries.affectedWorkspaceUsers(participation).forEach(this::user);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void workspaceMember(UUID member) {
    user(queries.workspaceMemberUser(member));
  }
}
