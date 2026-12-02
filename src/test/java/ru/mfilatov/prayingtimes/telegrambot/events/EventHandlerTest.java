/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.events;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class EventHandlerTest {

  private static final long CHAT_ID = 99L;

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final EventHandler handler = new EventHandler(registry);

  @ParameterizedTest
  @EnumSource(
      value = EventType.class,
      names = {"NEW_USER", "CHANGE_LOCATION", "TIMES_REQUEST", "HELP", "START", "RATE_LIMITED"})
  void recordsCommandsWithoutADescription(EventType eventType) {
    switch (eventType) {
      case NEW_USER -> handler.newUser(CHAT_ID);
      case CHANGE_LOCATION -> handler.changeLocation(CHAT_ID);
      case TIMES_REQUEST -> handler.timesRequest(CHAT_ID);
      case HELP -> handler.help(CHAT_ID);
      case START -> handler.start(CHAT_ID);
      case RATE_LIMITED -> handler.rateLimited(CHAT_ID);
      default -> throw new IllegalArgumentException("Unsupported event type: " + eventType);
    }

    assertThat(count(eventType)).isEqualTo(1);
  }

  @Test
  void recordsErrors() {
    handler.error(CHAT_ID, "provider unavailable");

    assertThat(count(EventType.ERROR)).isEqualTo(1);
  }

  @Test
  void recordsUnknownCommands() {
    handler.unknownCommand(CHAT_ID, "/does-not-exist");

    assertThat(count(EventType.UNKNOWN_COMMAND)).isEqualTo(1);
  }

  @Test
  void countsEveryOccurrence() {
    handler.newUser(CHAT_ID);
    handler.newUser(CHAT_ID);

    assertThat(count(EventType.NEW_USER)).isEqualTo(2);
  }

  private double count(EventType type) {
    return registry
        .get(EventHandler.METRIC_NAME)
        .tag("type", type.name())
        .counter()
        .count();
  }
}
