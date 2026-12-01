/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import ru.mfilatov.prayingtimes.telegrambot.entities.Event;
import ru.mfilatov.prayingtimes.telegrambot.repositories.EventRepository;

class EventHandlerTest {

  private static final long CHAT_ID = 99L;

  private final EventRepository repository = mock(EventRepository.class);
  private final EventHandler handler = new EventHandler(repository);

  @BeforeEach
  void saveReturnsItsArgument() {
    when(repository.save(any(Event.class))).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @ParameterizedTest
  @EnumSource(
      value = EventType.class,
      names = {"NEW_USER", "CHANGE_LOCATION", "TIMES_REQUEST", "HELP", "START"})
  void recordsCommandsWithoutADescription(EventType eventType) {
    switch (eventType) {
      case NEW_USER -> handler.newUser(CHAT_ID);
      case CHANGE_LOCATION -> handler.changeLocation(CHAT_ID);
      case TIMES_REQUEST -> handler.timesRequest(CHAT_ID);
      case HELP -> handler.help(CHAT_ID);
      case START -> handler.start(CHAT_ID);
      default -> throw new IllegalArgumentException("Unsupported event type: " + eventType);
    }

    Event saved = savedEvent();
    assertThat(saved.getEventType()).isEqualTo(eventType);
    assertThat(saved.getChatId()).isEqualTo(CHAT_ID);
    assertThat(saved.getDescription()).isEmpty();
    assertThat(saved.getTimestamp()).isNotNull();
  }

  @Test
  void recordsErrorsWithTheirDescription() {
    handler.error(CHAT_ID, "provider unavailable");

    Event saved = savedEvent();
    assertThat(saved.getEventType()).isEqualTo(EventType.ERROR);
    assertThat(saved.getDescription()).isEqualTo("provider unavailable");
  }

  @Test
  void recordsUnknownCommandsWithTheirDescription() {
    handler.unknownCommand(CHAT_ID, "/does-not-exist");

    Event saved = savedEvent();
    assertThat(saved.getEventType()).isEqualTo(EventType.UNKNOWN_COMMAND);
    assertThat(saved.getDescription()).isEqualTo("/does-not-exist");
  }

  @Test
  void eachCallSavesExactlyOneEvent() {
    handler.newUser(CHAT_ID);
    handler.newUser(CHAT_ID);

    verify(repository, times(2)).save(any(Event.class));
  }

  private Event savedEvent() {
    ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
    verify(repository).save(captor.capture());
    return captor.getValue();
  }
}
