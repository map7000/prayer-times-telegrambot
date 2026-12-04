/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.clients;

import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import ru.mfilatov.prayingtimes.models.IdentityType;
import ru.mfilatov.prayingtimes.models.PrayerTimesCalculationMethod;
import ru.mfilatov.prayingtimes.models.dto.UserPreferencesRequest;
import ru.mfilatov.prayingtimes.models.dto.UserPreferencesResponse;

/** Reads and writes the Telegram user's saved preferences in the timeskeeper service. */
@Component
public class UserClient {

  private static final String API_KEY_HEADER = "X-Internal-Api-Key";

  private final RestClient restClient;

  @Value("${internal.api.key:}")
  private String apiKey;

  public UserClient(
      RestClient.Builder restClientBuilder,
      @Value("${api.users.url:http://localhost:8080/api/v1/users}") String baseUrl) {
    this.restClient = restClientBuilder.baseUrl(baseUrl).build();
  }

  public Optional<UserPreferencesResponse> getPreferences(long telegramId) {
    try {
      return Optional.ofNullable(
          restClient
              .get()
              .uri("/{type}/{externalId}", IdentityType.TELEGRAM, telegramId)
              .header(API_KEY_HEADER, apiKey)
              .retrieve()
              .body(UserPreferencesResponse.class));
    } catch (HttpClientErrorException.NotFound e) {
      return Optional.empty();
    }
  }

  public UserPreferencesResponse saveLocation(long telegramId, double latitude, double longitude) {
    return update(telegramId, new UserPreferencesRequest(latitude, longitude, null, null));
  }

  public UserPreferencesResponse setMethod(
      long telegramId, PrayerTimesCalculationMethod method) {
    return update(telegramId, new UserPreferencesRequest(null, null, null, method));
  }

  private UserPreferencesResponse update(long telegramId, UserPreferencesRequest request) {
    return restClient
        .put()
        .uri("/{type}/{externalId}", IdentityType.TELEGRAM, telegramId)
        .header(API_KEY_HEADER, apiKey)
        .contentType(MediaType.APPLICATION_JSON)
        .body(request)
        .retrieve()
        .body(UserPreferencesResponse.class);
  }
}
