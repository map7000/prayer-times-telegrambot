/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.chat.Chat;
import org.telegram.telegrambots.meta.api.objects.location.Location;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.generics.TelegramClient;
import ru.mfilatov.prayingtimes.models.PrayerTimesCalculationMethod;
import ru.mfilatov.prayingtimes.models.dto.UserPreferencesResponse;
import ru.mfilatov.prayingtimes.telegrambot.clients.TimesClient;
import ru.mfilatov.prayingtimes.telegrambot.clients.UserClient;
import ru.mfilatov.prayingtimes.telegrambot.counter.RateLimiterService;
import ru.mfilatov.prayingtimes.telegrambot.events.EventHandler;

class PrayingTimesAzanBotTest {

  private static final long CHAT_ID = 123L;

  private final TimesClient timesClient = mock(TimesClient.class);
  private final UserClient users = mock(UserClient.class);
  private final EventHandler events = mock(EventHandler.class);
  private final RateLimiterService rateLimiter = mock(RateLimiterService.class);
  private final TelegramClient telegramClient = mock(TelegramClient.class);

  private final PrayingTimesAzanBot bot =
      new PrayingTimesAzanBot(
          timesClient, events, users, rateLimiter, telegramClient, "test-token");

  @BeforeEach
  void allowRequests() {
    when(rateLimiter.isRateLimited(CHAT_ID)).thenReturn(false);
  }

  @Test
  void ignoresUpdatesWithoutAMessage() {
    Update update = new Update();

    bot.consume(update);

    verifyNoInteractions(telegramClient, rateLimiter, users);
  }

  @Test
  void acceptsCommandsAddressedToTheBotInGroups() throws Exception {
    bot.consume(textUpdate("/start@my_prayer_bot"));

    assertThat(sentText()).isEqualTo(Constants.MENU_MESSAGE);
  }

  @Test
  void bareSetMethodShowsTheMethodList() throws Exception {
    bot.consume(textUpdate("/set_method"));

    assertThat(sentText()).contains("/set_method_").contains("MWL");
  }

  @Test
  void usesTheUsersTimezoneForToday() throws Exception {
    String timezone = "Pacific/Kiritimati";
    when(users.getPreferences(CHAT_ID))
        .thenReturn(Optional.of(preferences(timezone)));
    when(timesClient.getTimes(anyString(), anyDouble(), anyDouble(), any(), anyString()))
        .thenReturn(ResponseEntity.ok().build());

    bot.consume(textUpdate("/prayertimes"));

    ArgumentCaptor<String> date = ArgumentCaptor.forClass(String.class);
    verify(timesClient)
        .getTimes(
            date.capture(),
            anyDouble(),
            anyDouble(),
            eq(PrayerTimesCalculationMethod.MWL),
            eq(timezone));
    assertThat(date.getValue()).isEqualTo(LocalDate.now(ZoneId.of(timezone)).toString());
  }

  @Test
  void reportsBackendFailuresWithoutCrashing() throws Exception {
    when(users.getPreferences(anyLong()))
        .thenThrow(new ResourceAccessException("connection refused"));

    bot.consume(textUpdate("/prayertimes"));

    assertThat(sentText()).contains("temporarily unavailable");
  }

  @Test
  void savesALocationAndSendsPrayerTimes() throws Exception {
    when(users.getPreferences(CHAT_ID)).thenReturn(Optional.empty());
    when(users.saveLocation(eq(CHAT_ID), anyDouble(), anyDouble()))
        .thenReturn(preferences("Europe/Moscow"));
    when(timesClient.getTimes(anyString(), anyDouble(), anyDouble(), any(), anyString()))
        .thenReturn(ResponseEntity.ok().build());

    bot.consume(locationUpdate());

    verify(events).newUser(CHAT_ID);
    verify(users).saveLocation(CHAT_ID, 55.75, 37.62);
    assertThat(sentText()).isEqualTo("Unknown Error");
  }

  @Test
  void rateLimitedRequestsAreNotProcessed() throws Exception {
    when(rateLimiter.isRateLimited(CHAT_ID)).thenReturn(true);

    bot.consume(textUpdate("/start"));

    assertThat(sentText()).contains("Too many requests");
    verify(events).rateLimited(CHAT_ID);
    verify(users, never()).getPreferences(anyLong());
  }

  private static Update textUpdate(String text) {
    Message message =
        Message.builder()
            .messageId(1)
            .chat(Chat.builder().id(CHAT_ID).type("private").build())
            .text(text)
            .build();
    Update update = new Update();
    update.setUpdateId(1);
    update.setMessage(message);
    return update;
  }

  private static Update locationUpdate() {
    Location location = Location.builder().latitude(55.75).longitude(37.62).build();
    Message message =
        Message.builder()
            .messageId(2)
            .chat(Chat.builder().id(CHAT_ID).type("private").build())
            .location(location)
            .build();
    Update update = new Update();
    update.setUpdateId(2);
    update.setMessage(message);
    return update;
  }

  private static UserPreferencesResponse preferences(String timezone) {
    return new UserPreferencesResponse(
        UUID.randomUUID(),
        55.75,
        37.62,
        timezone,
        PrayerTimesCalculationMethod.MWL,
        List.of());
  }

  private String sentText() throws Exception {
    ArgumentCaptor<SendMessage> message = ArgumentCaptor.forClass(SendMessage.class);
    verify(telegramClient).execute(message.capture());
    return message.getValue().getText();
  }
}
