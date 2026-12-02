package com.vsp.file.shared.time;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Business time source ({@link Clock}): file/template/category/setting/audit timestamps, retention
 * and its cleanup, admin time ranges. Real time, unless {@code vsp.clock.follow-enabled=true}
 * (non-production): then it follows the VSP system clock of vsp-catalog-service. Deliberately on
 * real time ({@code Instant.now()}): presigned URL expiry (validated by object storage), the async
 * Job subsystem (claim/heartbeat/fallback), rate limits, error timestamps.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SystemClockProperties.class)
public class ClockConfig {

  @Bean
  SystemClock clock(ObjectProvider<MeterRegistry> meters) {
    SystemClock clock = new SystemClock(Clock.systemUTC());
    meters.ifAvailable(
        m ->
            Gauge.builder(
                    "vsp.clock.override.active", clock, c -> c.mode() == ClockMode.SYSTEM ? 0 : 1)
                .description("1 while the VSP system clock is overridden")
                .register(m));
    return clock;
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnProperty(name = "vsp.clock.follow-enabled", havingValue = "true")
  static class Follow {

    @Bean(destroyMethod = "close")
    SystemClockFollower systemClockFollower(
        SystemClock clock,
        SystemClockProperties properties,
        StringRedisTemplate redis,
        Environment env) {
      if (env.acceptsProfiles(Profiles.of("prod", "production"))) {
        throw new IllegalStateException("vsp.clock.follow-enabled must not be true in production");
      }
      return new SystemClockFollower(clock, properties, redis);
    }

    @Bean
    RedisMessageListenerContainer systemClockListener(
        RedisConnectionFactory connections,
        SystemClockFollower follower,
        SystemClockProperties properties) {
      RedisMessageListenerContainer container = new RedisMessageListenerContainer();
      container.setConnectionFactory(connections);
      container.addMessageListener(follower, new ChannelTopic(properties.topic()));
      return container;
    }
  }
}
