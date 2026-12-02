/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot;

import static ru.mfilatov.prayingtimes.telegrambot.Constants.*;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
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

  private static final Pattern ALPHANUMERIC_PATTERN =
      Pattern.compile("^[a-zA-Z0-9\\s.,!/?@_-]+$");

  @Autowired
  public PrayingTimesAzanBot(
      TimesClient timesClient,
      EventHandler events,
      UserClient users,
      RateLimiterService rateLimiter,
      @Value("${BOT_TOKEN:}") String token) {
    this(timesClient, events, users, rateLimiter, telegramClientFor(token), token);
  }

  private static TelegramClient telegramClientFor(String token) {
    if (token == null || token.isBlank()) {
      throw new IllegalStateException(
          "BOT_TOKEN is required; set it or disable the telegrambot profile");
    }
    return new OkHttpTelegramClient(token);
  }

  /** Visible for tests; lets the update handler run against a mocked Telegram client. */
  PrayingTimesAzanBot(
      TimesClient timesClient,
      EventHandler events,
      UserClient users,
      RateLimiterService rateLimiter,
      TelegramClient telegramClient,
      String token) {
    this.timesClient = timesClient;
    this.events = events;
    this.users = users;
    this.rateLimiter = rateLimiter;
    this.botToken = token;
    this.telegramClient = telegramClient;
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
    // Telegram also delivers edited messages, channel posts and callback queries.
    // Those have no `message`; ignore them instead of throwing an NPE.
    if (!update.hasMessage()) {
      log.debug("Ignoring update without a message: {}", update.getUpdateId());
      return;
    }

    var message = update.getMessage();
    Long chatId = message.getChatId();

    try {
      if (rateLimiter.isRateLimited(chatId)) {
        events.rateLimited(chatId);
        sendMessage(chatId, "⚠️ Too many requests. Please try again later.");
        return;
      }

      if (message.hasText()) {
        handleText(message.getText(), chatId);
      } else if (message.hasLocation()) {
        handleLocation(
            chatId,
            message.getLocation().getLatitude(),
            message.getLocation().getLongitude());
      }
    } catch (RestClientException e) {
      log.error("Prayer-times backend failed for chat {}", chatId, e);
      events.error(chatId, "Backend call failed: " + e.getMessage());
      sendMessage(
          chatId, "⚠️ Prayer times are temporarily unavailable. Please try again later.");
    }
  }

  private void handleText(String text, Long chatId) {
    if (!isValidInput(text)) {
      sendMessage(
          chatId, "⚠️ Invalid input. Please use only letters, numbers, and common symbols.");
      return;
    }

    // Strip the `@botname` suffix Telegram adds in groups and any arguments.
    String command = normalizeCommand(text);
    switch (command) {
      case "/start" -> sendStartMenu(chatId);
      case "/help" -> sendHelpMessage(chatId);
      case "/prayertimes" -> sendPrayerTimes(chatId);
      case String s when s.startsWith("/set_method") -> setMethod(command, chatId);
      case "/get_methods" -> getMethods(chatId);
      default -> sendDefaultMessage(chatId, text);
    }
  }

  private void handleLocation(Long chatId, double latitude, double longitude) {
    if (users.getPreferences(chatId).isEmpty()) {
      events.newUser(chatId);
    }

    var user = users.saveLocation(chatId, latitude, longitude);
    events.changeLocation(chatId);

    sendMessage(chatId, getPrayingTimes(user));
  }

  static String normalizeCommand(String text) {
    String trimmed = text.trim();
    int space = trimmed.indexOf(' ');
    String firstToken = space >= 0 ? trimmed.substring(0, space) : trimmed;
    int at = firstToken.indexOf('@');
    return at >= 0 ? firstToken.substring(0, at) : firstToken;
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

  private void setMethod(String command, Long chatId) {
    String rawMethod = command.substring("/set_method".length());
    String method = rawMethod.startsWith("_") ? rawMethod.substring(1) : rawMethod;

    if (method.isBlank()) {
      sendMessage(
          chatId,
          "Choose a calculation method with /set_method_<name>:\n" + POSSIBLE_CALCULATION_METHODS);
      return;
    }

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

  private static LocalDate todayIn(String timezone) {
    try {
      return LocalDate.now(ZoneId.of(timezone));
    } catch (DateTimeException e) {
      log.warn("Unknown user timezone '{}'; falling back to UTC", timezone);
      return LocalDate.now(ZoneOffset.UTC);
    }
  }

  private String getPrayingTimes(UserPreferencesResponse user) {
    if (user.latitude() == null || user.longitude() == null || user.timezone() == null) {
      return "🕋Please share your location to get prayer times.";
    }

    LocalDate today = todayIn(user.timezone());
    var response =
        timesClient.getTimes(
            today.toString(),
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
        today,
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
