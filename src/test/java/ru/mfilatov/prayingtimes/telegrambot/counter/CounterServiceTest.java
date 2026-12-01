/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.counter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import ru.mfilatov.prayingtimes.telegrambot.entities.Counter;
import ru.mfilatov.prayingtimes.telegrambot.repositories.CounterRepository;

class CounterServiceTest {

  private static final long CHAT_ID = 42L;

  private final CounterRepository repository = mock(CounterRepository.class);
  private final CounterService service = new CounterService(repository);

  @BeforeEach
  void saveReturnsItsArgument() {
    when(repository.save(any(Counter.class))).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  void incrementCreatesAndSavesACounterForANewChat() {
    when(repository.findById(CHAT_ID)).thenReturn(Optional.empty());

    service.increment(CHAT_ID);

    Counter saved = savedCounter();
    assertThat(saved.getChatId()).isEqualTo(CHAT_ID);
    assertThat(saved.getCounterValue()).isEqualTo(1);
    assertThat(saved.getInitialTime()).isNotNull();
  }

  @Test
  void incrementUpdatesAnExistingCounterAndKeepsItsStartTime() {
    Counter existing = counter(5, 1_000L);
    when(repository.findById(CHAT_ID)).thenReturn(Optional.of(existing));

    service.increment(CHAT_ID);

    Counter saved = savedCounter();
    assertThat(saved.getCounterValue()).isEqualTo(6);
    assertThat(saved.getInitialTime()).isEqualTo(1_000L);
  }

  @Test
  void decrementUpdatesAnExistingCounter() {
    Counter existing = counter(5, 1_000L);
    when(repository.findById(CHAT_ID)).thenReturn(Optional.of(existing));

    service.decrement(CHAT_ID);

    assertThat(savedCounter().getCounterValue()).isEqualTo(4);
  }

  @Test
  void decrementCreatesANewCounterWhenNoneExists() {
    when(repository.findById(CHAT_ID)).thenReturn(Optional.empty());

    service.decrement(CHAT_ID);

    assertThat(savedCounter().getCounterValue()).isEqualTo(-1);
  }

  @Test
  void currentValueIsZeroForAnUnknownChat() {
    when(repository.findById(CHAT_ID)).thenReturn(Optional.empty());

    assertThat(service.getCurrentValue(CHAT_ID)).isZero();
  }

  @Test
  void currentValueIsReadFromTheExistingCounter() {
    when(repository.findById(CHAT_ID)).thenReturn(Optional.of(counter(7, 1_000L)));

    assertThat(service.getCurrentValue(CHAT_ID)).isEqualTo(7);
  }

  @Test
  void initialTimeIsSetForAnUnknownChat() {
    when(repository.findById(CHAT_ID)).thenReturn(Optional.empty());

    long before = System.currentTimeMillis();
    Long initialTime = service.getInitialTime(CHAT_ID);

    assertThat(initialTime).isBetween(before, System.currentTimeMillis());
  }

  @Test
  void initialTimeIsReadFromTheExistingCounter() {
    when(repository.findById(CHAT_ID)).thenReturn(Optional.of(counter(7, 5_000L)));

    assertThat(service.getInitialTime(CHAT_ID)).isEqualTo(5_000L);
  }

  @Test
  void resetClearsTheValueAndRestartsTheWindow() {
    Counter existing = counter(9, 1_000L);
    when(repository.findById(CHAT_ID)).thenReturn(Optional.of(existing));

    long before = System.currentTimeMillis();
    service.reset(CHAT_ID);

    Counter saved = savedCounter();
    assertThat(saved.getCounterValue()).isZero();
    assertThat(saved.getInitialTime()).isBetween(before, System.currentTimeMillis());
  }

  private Counter savedCounter() {
    ArgumentCaptor<Counter> captor = ArgumentCaptor.forClass(Counter.class);
    verify(repository).save(captor.capture());
    return captor.getValue();
  }

  private static Counter counter(int value, long initialTime) {
    Counter counter = new Counter(CHAT_ID);
    counter.setCounterValue(value);
    counter.setInitialTime(initialTime);
    return counter;
  }
}
