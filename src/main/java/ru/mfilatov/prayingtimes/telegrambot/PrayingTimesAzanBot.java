/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot;

import static ru.mfilatov.prayingtimes.telegrambot.Constants.*;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.interfaces.LongPollingUpdateConsumer;
import org.telegram.telegrambots.longpolling.starter.SpringLongPollingBot;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;
import ru.mfilatov.prayingtimes.models.PrayerTimesCalculationMethod;
import ru.mfilatov.prayingtimes.models.dto.UserPreferencesResponse;
import ru.mfilatov.prayingtimes.telegrambot.clients.TimesClient;
import ru.mfilatov.prayingtimes.telegrambot.clients.UserClient;
import ru.mfilatov.prayingtimes.telegrambot.counter.RateLimiterService;
import ru.mfilatov.prayingtimes.telegrambot.events.EventHandler;

@Slf4j
@Component
public class PrayingTimesAzanBot
    implements SpringLongPollingBot, LongPollingSingleThreadUpdateConsumer {

  private final TelegramClient telegramClient;
  private final TimesClient timesClient;
  private final UserClient users;
  private final EventHandler events;
  private final RateLimiterService rateLimiter;
  private final String botToken;

  private static final Pattern ALPHANUMERIC_PATTERN = Pattern.compile("^[a-zA-Z0-9\\s.,!/?-_]+$");

  public PrayingTimesAzanBot(
      TimesClient timesClient,
      EventHandler events,
      UserClient users,
      RateLimiterService rateLimiter,
      @Value("${BOT_TOKEN}") String token) {
    this.timesClient = timesClient;
    this.events = events;
    this.users = users;
    this.rateLimiter = rateLimiter;
    this.botToken = token;

    this.telegramClient = new OkHttpTelegramClient(getBotToken());
  }

  @Override
  public String getBotToken() {
    return this.botToken;
  }

  @Override
  public LongPollingUpdateConsumer getUpdatesConsumer() {
    return this;
  }

  @Override
  public void consume(Update update) {

    Long chatId = update.getMessage().getChatId();

    if (rateLimiter.isRateLimited(chatId)) {
      sendMessage(chatId, "⚠️ Too many requests. Please try again later.");
      return;
    }

    if (update.hasMessage() && update.getMessage().hasText()) {
      if (!isValidInput(update.getMessage().getText())) {
        sendMessage(
            chatId, "⚠️ Invalid input. Please use only letters, numbers, and common symbols.");
        return;
      }
      var message = update.getMessage();

      switch (message.getText()) {
        case "/start" -> sendStartMenu(chatId);
        case "/help" -> sendHelpMessage(chatId);
        case "/prayertimes" -> sendPrayerTimes(chatId);
        case String s when s.startsWith("/set_method") -> setMethod(message.getText(), chatId);
        case "/get_methods" -> getMethods(chatId);
        default -> sendDefaultMessage(chatId, message.getText());
      }
    }

    if (update.hasMessage() && update.getMessage().hasLocation()) {
      var location = update.getMessage().getLocation();
      if (users.getPreferences(chatId).isEmpty()) {
        events.newUser(chatId);
      }

      var user = users.saveLocation(chatId, location.getLatitude(), location.getLongitude());
      events.changeLocation(chatId);

      sendMessage(chatId, getPrayingTimes(user));
    }
  }

  private boolean isValidInput(String input) {
    return ALPHANUMERIC_PATTERN.matcher(input).matches();
  }

  private void sendMessage(Long chatId, String text) {
    SendMessage message = SendMessage.builder().chatId(chatId).text(text).build();
    try {
      telegramClient.execute(message);
    } catch (TelegramApiException e) {
      events.error(chatId, "Failed to send message: " + e.getMessage());
    }
  }

  private void sendHelpMessage(Long chatId) {
    events.help(chatId);
    sendMessage(chatId, HELP_MESSAGE);
  }

  private void sendPrayerTimes(Long chatId) {
    events.timesRequest(chatId);
    var user = users.getPreferences(chatId);
    if (user.isEmpty()) {
      sendMessage(chatId, "🕋Please share your location to get prayer times.");
      return;
    }

    sendMessage(chatId, getPrayingTimes(user.get()));
  }

  private void sendDefaultMessage(Long chatId, String description) {
    events.unknownCommand(chatId, description);
    sendMessage(chatId, DEFAULT_MESSAGE);
  }

  private void sendStartMenu(Long chatId) {
    events.start(chatId);
    sendMessage(chatId, MENU_MESSAGE);
  }

  private void getMethods(Long chatId) {
    sendMessage(chatId, POSSIBLE_CALCULATION_METHODS);
  }

  private void setMethod(String text, Long chatId) {
    var method = text.replace("/set_method_", "");
    if (Arrays.stream(PrayerTimesCalculationMethod.values())
        .anyMatch(a -> a.name().equals(method))) {
      if (users.getPreferences(chatId).isEmpty()) {
        events.newUser(chatId);
      }
      users.setMethod(chatId, PrayerTimesCalculationMethod.fromName(method));
      sendMessage(chatId, "Calculation method was successfully set");
    } else {
      sendMessage(chatId, "Unknown calculation method");
    }
  }

  private String getPrayingTimes(UserPreferencesResponse user) {
    if (user.latitude() == null || user.longitude() == null || user.timezone() == null) {
      return "🕋Please share your location to get prayer times.";
    }

    var response =
        timesClient.getTimes(
            LocalDate.now().toString(),
            user.latitude(),
            user.longitude(),
            user.method(),
            user.timezone());
    if (Objects.isNull(response.getBody())) {
      return "Unknown Error";
    }

    var times = response.getBody();
    return String.format(
        "Date: %s\nTimezone: %s\nMethod: %s\nImsak:\t%s\nFajr:\t%s\nSunrise:\t%s\n"
            + "Dhuhr:\t%s\nAsr:\t%s\nSunset:\t%s\nMaghrib:\t%s\nIsha:\t%s,\nMidnight:\t%s",
        LocalDate.now().toString(),
        user.timezone(),
        user.method().getDescription(),
        times.data().imsak(),
        times.data().fajr(),
        times.data().sunrise(),
        times.data().dhuhr(),
        times.data().asr(),
        times.data().sunset(),
        times.data().maghrib(),
        times.data().isha(),
        times.data().midnight());
  }
}
