/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.counter;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * In-memory, per-chat sliding-window rate limiter. The bot has no database; state is lost on
 * restart, which is acceptable for a best-effort abuse guard.
 */
@Service
public class RateLimiterService {
  static final int MAX_REQUESTS_PER_USER = 10;
  static final long RATE_LIMIT_TIME_WINDOW_MS = 60_000;

  private static final int CLEANUP_THRESHOLD = 10_000;

  private final Map<Long, Window> windows = new ConcurrentHashMap<>();
  private final Clock clock;
  private final Counter rateLimited;
  private volatile long lastCleanup;

  @Autowired
  public RateLimiterService(MeterRegistry registry) {
    this(registry, Clock.systemUTC());
  }

  RateLimiterService(MeterRegistry registry, Clock clock) {
    this.clock = clock;
    this.rateLimited =
        Counter.builder("prayer_times_bot_rate_limited")
            .description("Requests rejected by the per-chat rate limiter")
            .register(registry);
  }

  public boolean isRateLimited(Long chatId) {
    long now = clock.millis();
    boolean[] limited = {false};

    windows.compute(
        chatId,
        (id, existing) -> {
          if (existing == null || now - existing.start >= RATE_LIMIT_TIME_WINDOW_MS) {
            return new Window(now, 1);
          }
          if (existing.count >= MAX_REQUESTS_PER_USER) {
            limited[0] = true;
            return existing;
          }
          existing.count++;
          return existing;
        });

    if (limited[0]) {
      rateLimited.increment();
    } else if (windows.size() > CLEANUP_THRESHOLD
        && now - lastCleanup >= RATE_LIMIT_TIME_WINDOW_MS) {
      lastCleanup = now;
      windows.entrySet().removeIf(entry -> now - entry.getValue().start >= RATE_LIMIT_TIME_WINDOW_MS);
    }

    return limited[0];
  }

  /** Visible for tests. */
  int currentCount(Long chatId) {
    Window window = windows.get(chatId);
    return window == null ? 0 : window.count;
  }

  private static final class Window {
    private final long start;
    private int count;

    private Window(long start, int count) {
      this.start = start;
      this.count = count;
    }
  }
}
