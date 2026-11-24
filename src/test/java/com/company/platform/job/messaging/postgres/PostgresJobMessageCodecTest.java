package com.company.platform.job.messaging.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.platform.job.domain.JobType;
import com.company.platform.job.messaging.JobMessage;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PostgresJobMessageCodecTest {

  @Test
  void should_roundTrip_when_encodingAndDecoding() {
    JobMessage message = new JobMessage(UUID.randomUUID(), JobType.EXPORT_USER_CSV);
    assertThat(PostgresJobMessageCodec.decode(PostgresJobMessageCodec.encode(message)))
        .contains(message);
  }

  @Test
  void should_returnEmpty_when_payloadMalformed() {
    assertThat(PostgresJobMessageCodec.decode(null)).isEmpty();
    assertThat(PostgresJobMessageCodec.decode("no-separator")).isEmpty();
    assertThat(PostgresJobMessageCodec.decode("not-a-uuid:EXPORT_USER_CSV")).isEmpty();
    assertThat(PostgresJobMessageCodec.decode(UUID.randomUUID() + ":UNKNOWN_TYPE")).isEmpty();
  }
}
