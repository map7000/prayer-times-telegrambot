/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.counter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import ru.mfilatov.prayingtimes.telegrambot.entities.Counter;
import ru.mfilatov.prayingtimes.telegrambot.repositories.CounterRepository;

class RateLimiterServiceTest {

  private static final long CHAT_ID = 7L;
  private static final int MAX_REQUESTS = 10;

  @Test
  void allowsTenRequestsPerMinuteAndBlocksTheEleventh() {
    RateLimiterService limiter = limiterWithInMemoryStorage();

    for (int request = 1; request <= MAX_REQUESTS; request++) {
      assertThat(limiter.isRateLimited(CHAT_ID)).as("request %d", request).isFalse();
    }

    assertThat(limiter.isRateLimited(CHAT_ID)).isTrue();
  }

  @Test
  void blockedRequestsDoNotAdvanceTheCounter() {
    Map<Long, Counter> storage = new HashMap<>();
    CounterRepository repository = inMemoryRepository(storage);
    RateLimiterService limiter = new RateLimiterService(new CounterService(repository));
    storage.put(CHAT_ID, counter(MAX_REQUESTS, System.currentTimeMillis()));

    assertThat(limiter.isRateLimited(CHAT_ID)).isTrue();
    assertThat(storage.get(CHAT_ID).getCounterValue()).isEqualTo(MAX_REQUESTS);
  }

  @Test
  void resetsTheWindowOneMinuteAfterTheFirstRequest() {
    Map<Long, Counter> storage = new HashMap<>();
    CounterRepository repository = inMemoryRepository(storage);
    RateLimiterService limiter = new RateLimiterService(new CounterService(repository));
    storage.put(CHAT_ID, counter(MAX_REQUESTS, System.currentTimeMillis() - 61_000));

    assertThat(limiter.isRateLimited(CHAT_ID)).isFalse();
    // The request that opens a new window must be counted as well.
    assertThat(storage.get(CHAT_ID).getCounterValue()).isEqualTo(1);
  }

  @Test
  void stillBlocksInsideTheWindow() {
    Map<Long, Counter> storage = new HashMap<>();
    CounterRepository repository = inMemoryRepository(storage);
    RateLimiterService limiter = new RateLimiterService(new CounterService(repository));
    storage.put(CHAT_ID, counter(MAX_REQUESTS, System.currentTimeMillis() - 1_000));

    assertThat(limiter.isRateLimited(CHAT_ID)).isTrue();
  }

  @Test
  void anExpiredWindowDoesNotResetTheCounterWhenTheLimitIsNotReached() {
    CounterService counter = mock(CounterService.class);
    when(counter.getCurrentValue(anyLong())).thenReturn(MAX_REQUESTS - 1);

    RateLimiterService limiter = new RateLimiterService(counter);

    assertThat(limiter.isRateLimited(CHAT_ID)).isFalse();
    verify(counter).increment(CHAT_ID);
    verify(counter, never()).reset(anyLong());
  }

  private static RateLimiterService limiterWithInMemoryStorage() {
    CounterRepository repository = inMemoryRepository(new HashMap<>());
    return new RateLimiterService(new CounterService(repository));
  }

  private static CounterRepository inMemoryRepository(Map<Long, Counter> storage) {
    CounterRepository repository = mock(CounterRepository.class);
    when(repository.findById(anyLong()))
        .thenAnswer(invocation -> Optional.ofNullable(storage.get(invocation.getArgument(0))));
    when(repository.save(any(Counter.class)))
        .thenAnswer(
            invocation -> {
              Counter saved = invocation.getArgument(0);
              storage.put(saved.getChatId(), saved);
              return saved;
            });
    return repository;
  }

  private static Counter counter(int value, long initialTime) {
    Counter counter = new Counter(CHAT_ID);
    counter.setCounterValue(value);
    counter.setInitialTime(initialTime);
    return counter;
  }
}
