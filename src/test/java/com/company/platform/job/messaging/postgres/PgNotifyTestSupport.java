package com.company.platform.job.messaging.postgres;

import java.time.Duration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * PostgresJobEventListener mở LISTEN bất đồng bộ lúc context start — NOTIFY phát trước thời điểm đó
 * sẽ không tới (ở production fallback poller đỡ). Test dựa vào NOTIFY phải chờ kênh có session
 * LISTEN.
 */
public final class PgNotifyTestSupport {

  private PgNotifyTestSupport() {}

  public static void awaitListening(JdbcTemplate jdbc, String channel) {
    long deadline = System.currentTimeMillis() + Duration.ofSeconds(15).toMillis();
    while (System.currentTimeMillis() < deadline) {
      Integer n =
          jdbc.queryForObject(
              "SELECT count(*) FROM pg_stat_activity WHERE query ILIKE ?",
              Integer.class,
              "LISTEN " + channel + "%");
      if (n != null && n > 0) {
        return;
      }
      try {
        Thread.sleep(100);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(e);
      }
    }
    throw new AssertionError("Kênh " + channel + " chưa có session LISTEN sau 15s");
  }
}
