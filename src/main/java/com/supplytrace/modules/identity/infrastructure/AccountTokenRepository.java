package com.supplytrace.modules.identity.infrastructure;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AccountTokenRepository {
  private final JdbcTemplate jdbc;

  public java.time.Instant now() {
    return jdbc.queryForObject("select CURRENT_TIMESTAMP", java.time.OffsetDateTime.class)
        .toInstant();
  }

  public void create(UUID user, String purpose, String hash, int ttlSeconds) {
    jdbc.update(
        "insert into account_tokens(id,user_id,purpose,token_hash,expires_at) values"
            + " (?,?,?,?,CURRENT_TIMESTAMP + (? * interval '1 second'))",
        UUID.randomUUID(),
        user,
        purpose,
        hash,
        ttlSeconds);
  }

  public Optional<UUID> owner(String hash, String purpose) {
    return jdbc
        .queryForList(
            "select user_id from account_tokens where token_hash=? and purpose=?",
            UUID.class,
            hash,
            purpose)
        .stream()
        .findFirst();
  }

  public Optional<String> activeEmail(String hash, String purpose) {
    return jdbc
        .queryForList(
            """
            select u.email from account_tokens t join users u on u.id=t.user_id
            where t.token_hash=? and t.purpose=?
              and t.used_at is null and t.expires_at>CURRENT_TIMESTAMP
              and u.status='ACTIVE'
            """,
            String.class,
            hash,
            purpose)
        .stream()
        .findFirst();
  }

  public boolean consume(String hash, String purpose) {
    return jdbc.update(
            """
            update account_tokens set used_at=CURRENT_TIMESTAMP
            where token_hash=? and purpose=? and used_at is null and expires_at>CURRENT_TIMESTAMP
            """,
            hash,
            purpose)
        == 1;
  }

  public void invalidate(UUID user, String purpose) {
    jdbc.update(
        "update account_tokens set used_at=CURRENT_TIMESTAMP where user_id=? and purpose=? and"
            + " used_at is null",
        user,
        purpose);
  }
}
