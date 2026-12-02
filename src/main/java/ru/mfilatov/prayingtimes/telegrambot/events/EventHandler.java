/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.events;

import org.springframework.stereotype.Service;
import ru.mfilatov.prayingtimes.telegrambot.entities.Event;
import ru.mfilatov.prayingtimes.telegrambot.repositories.EventRepository;

@Service
public class EventHandler {
  private static final int MAX_DESCRIPTION_LENGTH = 255;

  private final EventRepository events;

  EventHandler(EventRepository events) {
    this.events = events;
  }

  public void newUser(Long chatId) {
    saveEvent(EventType.NEW_USER, chatId);
  }

  public void changeLocation(Long chatId) {
    saveEvent(EventType.CHANGE_LOCATION, chatId);
  }

  public void timesRequest(Long chatId) {
    saveEvent(EventType.TIMES_REQUEST, chatId);
  }

  public void help(Long chatId) {
    saveEvent(EventType.HELP, chatId);
  }

  public void start(Long chatId) {
    saveEvent(EventType.START, chatId);
  }

  public void error(Long chatId, String description) {
    saveEvent(EventType.ERROR, chatId, description);
  }

  public void unknownCommand(Long chatId, String description) {
    saveEvent(EventType.UNKNOWN_COMMAND, chatId, description);
  }

  private void saveEvent(EventType eventType, Long chatId, String description) {
    var event = new Event();
    event.setEventType(eventType);
    event.setChatId(chatId);
    event.setDescription(truncate(description));
    event.setTimestamp(System.currentTimeMillis());
    events.save(event);
  }

  private static String truncate(String description) {
    if (description == null || description.length() <= MAX_DESCRIPTION_LENGTH) {
      return description;
    }
    return description.substring(0, MAX_DESCRIPTION_LENGTH);
  }

  private void saveEvent(EventType eventType, Long chatId) {
    saveEvent(eventType, chatId, "");
  }
}
