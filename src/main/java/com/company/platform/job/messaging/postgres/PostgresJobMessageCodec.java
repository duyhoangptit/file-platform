package com.company.platform.job.messaging.postgres;

import com.company.platform.job.domain.JobType;
import com.company.platform.job.messaging.JobMessage;
import java.util.Optional;
import java.util.UUID;

/** Payload NOTIFY dạng {@code <jobId>:<jobType>} (giới hạn payload Postgres 8000 byte, dư thừa). */
final class PostgresJobMessageCodec {

  private PostgresJobMessageCodec() {}

  static String encode(JobMessage message) {
    return message.jobId() + ":" + message.jobType().name();
  }

  /** Empty khi payload lạ (bỏ qua; fallback poller vẫn là lưới an toàn). */
  static Optional<JobMessage> decode(String payload) {
    if (payload == null) {
      return Optional.empty();
    }
    int sep = payload.indexOf(':');
    if (sep <= 0) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          new JobMessage(
              UUID.fromString(payload.substring(0, sep)),
              JobType.valueOf(payload.substring(sep + 1))));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
