/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.events;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.EnumMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Records bot activity as Prometheus counters instead of persisting it to a database. */
@Slf4j
@Service
public class EventHandler {

  static final String METRIC_NAME = "prayer_times_bot_events";

  private final Map<EventType, Counter> counters = new EnumMap<>(EventType.class);

  EventHandler(MeterRegistry registry) {
    for (EventType type : EventType.values()) {
      counters.put(
          type,
          Counter.builder(METRIC_NAME)
              .description("Telegram bot events by type")
              .tag("type", type.name())
              .register(registry));
    }
  }

  public void newUser(Long chatId) {
    record(EventType.NEW_USER, chatId, null);
  }

  public void changeLocation(Long chatId) {
    record(EventType.CHANGE_LOCATION, chatId, null);
  }

  public void timesRequest(Long chatId) {
    record(EventType.TIMES_REQUEST, chatId, null);
  }

  public void help(Long chatId) {
    record(EventType.HELP, chatId, null);
  }

  public void start(Long chatId) {
    record(EventType.START, chatId, null);
  }

  public void rateLimited(Long chatId) {
    record(EventType.RATE_LIMITED, chatId, null);
  }

  public void error(Long chatId, String description) {
    log.warn("Bot error for chat {}: {}", chatId, description);
    record(EventType.ERROR, chatId, description);
  }

  public void unknownCommand(Long chatId, String description) {
    record(EventType.UNKNOWN_COMMAND, chatId, description);
  }

  private void record(EventType type, Long chatId, String description) {
    counters.get(type).increment();
    if (description != null && !description.isBlank()) {
      log.debug("Event {} for chat {}: {}", type, chatId, description);
    }
  }
}
