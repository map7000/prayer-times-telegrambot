/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.counter;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RateLimiterServiceTest {

  private static final long CHAT_ID = 7L;
  private static final long OTHER_CHAT_ID = 8L;
  private static final int MAX_REQUESTS = 10;

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
  private final RateLimiterService limiter = new RateLimiterService(registry, clock);

  @Test
  void allowsTenRequestsPerMinuteAndBlocksTheEleventh() {
    for (int request = 1; request <= MAX_REQUESTS; request++) {
      assertThat(limiter.isRateLimited(CHAT_ID)).as("request %d", request).isFalse();
    }

    assertThat(limiter.isRateLimited(CHAT_ID)).isTrue();
  }

  @Test
  void blockedRequestsDoNotAdvanceTheCounter() {
    for (int request = 0; request < MAX_REQUESTS; request++) {
      limiter.isRateLimited(CHAT_ID);
    }

    assertThat(limiter.isRateLimited(CHAT_ID)).isTrue();
    assertThat(limiter.currentCount(CHAT_ID)).isEqualTo(MAX_REQUESTS);
  }

  @Test
  void resetsTheWindowOneMinuteAfterTheFirstRequest() {
    for (int request = 0; request < MAX_REQUESTS; request++) {
      limiter.isRateLimited(CHAT_ID);
    }

    clock.advance(Duration.ofSeconds(61));

    assertThat(limiter.isRateLimited(CHAT_ID)).isFalse();
    assertThat(limiter.currentCount(CHAT_ID)).isEqualTo(1);
  }

  @Test
  void stillBlocksInsideTheWindow() {
    for (int request = 0; request < MAX_REQUESTS; request++) {
      limiter.isRateLimited(CHAT_ID);
    }

    clock.advance(Duration.ofSeconds(30));

    assertThat(limiter.isRateLimited(CHAT_ID)).isTrue();
  }

  @Test
  void tracksEachChatSeparately() {
    for (int request = 0; request < MAX_REQUESTS; request++) {
      limiter.isRateLimited(CHAT_ID);
    }

    assertThat(limiter.isRateLimited(OTHER_CHAT_ID)).isFalse();
  }

  @Test
  void countsRejectedRequests() {
    for (int request = 0; request < MAX_REQUESTS; request++) {
      limiter.isRateLimited(CHAT_ID);
    }

    limiter.isRateLimited(CHAT_ID);
    limiter.isRateLimited(CHAT_ID);

    assertThat(registry.get("prayer_times_bot_rate_limited").counter().count()).isEqualTo(2);
  }

  private static final class MutableClock extends Clock {

    private Instant instant;

    private MutableClock(Instant instant) {
      this.instant = instant;
    }

    private void advance(Duration duration) {
      instant = instant.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
