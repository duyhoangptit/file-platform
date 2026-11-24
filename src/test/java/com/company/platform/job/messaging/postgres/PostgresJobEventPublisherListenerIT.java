package com.company.platform.job.messaging.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.platform.job.domain.JobType;
import com.company.platform.job.messaging.JobEventConsumer;
import com.company.platform.job.messaging.JobMessage;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** LISTEN/NOTIFY thật trên PostgreSQL: giao nhận, chỉ phát khi COMMIT, tự kết nối lại. */
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
@Testcontainers
class PostgresJobEventPublisherListenerIT {

  @Container @ServiceConnection
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("messaging.provider", () -> "postgres");
    registry.add("app.job.notify.channel", () -> "file_job_events_it");
    registry.add("app.job.fallback-poller.interval", () -> "5m");
  }

  @Autowired private PostgresJobEventPublisher publisher;
  @Autowired private LinkedBlockingQueue<JobMessage> received;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;

  @BeforeEach
  void clear() {
    received.clear();
  }

  @Test
  void should_deliverMessageToConsumers_when_published() throws Exception {
    JobMessage message = new JobMessage(UUID.randomUUID(), JobType.EXPORT_USER_CSV);
    awaitListening();
    publisher.publish(message);
    assertThat(received.poll(10, TimeUnit.SECONDS)).isEqualTo(message);
  }

  @Test
  void should_deliverOnlyAfterCommit_when_publishedInsideTransaction() throws Exception {
    JobMessage committed = new JobMessage(UUID.randomUUID(), JobType.IMPORT_PRODUCT);
    JobMessage rolledBack = new JobMessage(UUID.randomUUID(), JobType.IMPORT_PRODUCT);
    awaitListening();

    tx.executeWithoutResult(
        status -> {
          publisher.publish(rolledBack);
          status.setRollbackOnly();
        });
    tx.executeWithoutResult(
        status -> {
          publisher.publish(committed);
          // chưa commit: listener không được nhận gì
          try {
            assertThat(received.poll(500, TimeUnit.MILLISECONDS)).isNull();
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
        });

    assertThat(received.poll(10, TimeUnit.SECONDS)).isEqualTo(committed);
    assertThat(received.poll(1, TimeUnit.SECONDS)).as("notify của transaction rollback").isNull();
  }

  @Test
  void should_reconnectAndKeepDelivering_when_listenerConnectionKilled() throws Exception {
    awaitListening();
    jdbc.queryForList(
        "SELECT pg_terminate_backend(pid) FROM pg_stat_activity"
            + " WHERE query ILIKE 'LISTEN file_job_events_it%' AND pid <> pg_backend_pid()");
    awaitListening();

    JobMessage message = new JobMessage(UUID.randomUUID(), JobType.EXPORT_USER_CSV);
    publisher.publish(message);
    assertThat(received.poll(10, TimeUnit.SECONDS)).isEqualTo(message);
  }

  private void awaitListening() {
    PgNotifyTestSupport.awaitListening(jdbc, "file_job_events_it");
  }

  @TestConfiguration
  static class CapturingConsumerConfig {

    @Bean
    LinkedBlockingQueue<JobMessage> received() {
      return new LinkedBlockingQueue<>();
    }

    @Bean
    JobEventConsumer capturingConsumer(LinkedBlockingQueue<JobMessage> received) {
      return (message, ack) -> received.add(message);
    }
  }
}
