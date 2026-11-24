package com.company.platform.job.messaging.postgres;

import com.company.platform.job.messaging.Acknowledgement;
import com.company.platform.job.messaging.JobEventConsumer;
import com.company.platform.job.messaging.JobMessage;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * {@code LISTEN} trên một connection JDBC riêng (không lấy từ Hikari pool — connection này sống
 * suốt vòng đời app) và chuyển mỗi notification cho các {@link JobEventConsumer}.
 *
 * <p>Message chỉ là wake-up signal: notification phát lúc listener đang mất kết nối sẽ mất, nhưng
 * JobFallbackPoller vẫn quét PENDING job "già" nên không có job nào bị bỏ quên. Mất kết nối thì tự
 * kết nối lại với backoff tăng dần.
 */
@Component
@ConditionalOnProperty(
    prefix = "messaging",
    name = "provider",
    havingValue = "postgres",
    matchIfMissing = true)
public class PostgresJobEventListener implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(PostgresJobEventListener.class);
  private static final Acknowledgement NO_ACK =
      new Acknowledgement() {
        @Override
        public void acknowledge() {}

        @Override
        public void reject() {}
      };
  private static final Duration POLL_TIMEOUT = Duration.ofSeconds(1);
  private static final Duration MAX_BACKOFF = Duration.ofSeconds(30);

  private final JdbcConnectionDetails dataSource;
  private final List<JobEventConsumer> consumers;
  private final String channel;

  private volatile boolean running;
  private volatile Connection connection;
  private Thread thread;

  public PostgresJobEventListener(
      JdbcConnectionDetails dataSource,
      List<JobEventConsumer> consumers,
      @Value("${app.job.notify.channel:file_job_events}") String channel) {
    if (!channel.matches("[a-z_][a-z0-9_]{0,62}")) {
      throw new IllegalArgumentException("app.job.notify.channel không hợp lệ: " + channel);
    }
    this.dataSource = dataSource;
    this.consumers = consumers;
    this.channel = channel;
  }

  @Override
  public synchronized void start() {
    if (running) {
      return;
    }
    running = true;
    thread = Thread.ofPlatform().name("pg-notify-" + channel).daemon(true).start(this::loop);
  }

  @Override
  public synchronized void stop() {
    running = false;
    closeQuietly();
    if (thread != null) {
      thread.interrupt();
      try {
        thread.join(POLL_TIMEOUT.multipliedBy(3).toMillis());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  /** Bắt đầu sau DataSource/JPA, dừng trước chúng. */
  @Override
  public int getPhase() {
    return Integer.MAX_VALUE - 100;
  }

  private void loop() {
    Duration backoff = Duration.ofSeconds(1);
    while (running) {
      try (Connection conn = openConnection()) {
        connection = conn;
        try (Statement st = conn.createStatement()) {
          st.execute("LISTEN " + channel);
        }
        log.info("Đang LISTEN kênh Postgres '{}' cho job wake-up", channel);
        backoff = Duration.ofSeconds(1);
        PGConnection pg = conn.unwrap(PGConnection.class);
        while (running) {
          PGNotification[] notifications = pg.getNotifications((int) POLL_TIMEOUT.toMillis());
          if (notifications != null) {
            for (PGNotification n : notifications) {
              dispatch(n.getParameter());
            }
          }
        }
      } catch (SQLException e) {
        if (!running) {
          return;
        }
        log.warn(
            "LISTEN '{}' mất kết nối ({}), thử lại sau {}s",
            channel,
            e.getMessage(),
            backoff.toSeconds());
        sleep(backoff);
        backoff =
            backoff.multipliedBy(2).compareTo(MAX_BACKOFF) > 0
                ? MAX_BACKOFF
                : backoff.multipliedBy(2);
      } finally {
        connection = null;
      }
    }
  }

  private void dispatch(String payload) {
    Optional<JobMessage> message = PostgresJobMessageCodec.decode(payload);
    if (message.isEmpty()) {
      log.warn("Bỏ qua notification không hợp lệ trên '{}': {}", channel, payload);
      return;
    }
    for (JobEventConsumer consumer : consumers) {
      try {
        consumer.onMessage(message.get(), NO_ACK);
      } catch (RuntimeException e) {
        log.warn("Consumer lỗi khi xử lý {}: {}", message.get().jobId(), e.getMessage(), e);
      }
    }
  }

  private Connection openConnection() throws SQLException {
    return DriverManager.getConnection(
        dataSource.getJdbcUrl(), dataSource.getUsername(), dataSource.getPassword());
  }

  private void closeQuietly() {
    Connection c = connection;
    if (c != null) {
      try {
        c.close();
      } catch (SQLException ignored) {
        // đang dừng
      }
    }
  }

  private static void sleep(Duration d) {
    try {
      Thread.sleep(d.toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
