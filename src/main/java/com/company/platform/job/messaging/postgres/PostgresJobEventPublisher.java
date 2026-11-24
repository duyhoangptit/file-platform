package com.company.platform.job.messaging.postgres;

import com.company.platform.job.messaging.JobEventPublisher;
import com.company.platform.job.messaging.JobMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Wake-up signal qua PostgreSQL {@code NOTIFY} (mục 6.2 design doc) — không cần broker riêng, DB
 * vốn đã là source of truth. Gọi trong transaction thì Postgres chỉ phát notification khi COMMIT,
 * nên worker không bao giờ được đánh thức trước khi job thật sự nhìn thấy được.
 */
@Component
@ConditionalOnProperty(
    prefix = "messaging",
    name = "provider",
    havingValue = "postgres",
    matchIfMissing = true)
public class PostgresJobEventPublisher implements JobEventPublisher {

  private final JdbcTemplate jdbcTemplate;
  private final String channel;

  public PostgresJobEventPublisher(
      JdbcTemplate jdbcTemplate,
      @Value("${app.job.notify.channel:file_job_events}") String channel) {
    this.jdbcTemplate = jdbcTemplate;
    this.channel = channel;
  }

  @Override
  public void publish(JobMessage message) {
    jdbcTemplate.queryForObject(
        "SELECT pg_notify(?, ?)", Object.class, channel, PostgresJobMessageCodec.encode(message));
  }
}
