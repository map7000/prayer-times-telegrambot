/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.clients;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import ru.mfilatov.prayingtimes.models.PrayerTimesCalculationMethod;

class UserClientTest {

  private static final String BASE_URL = "http://timeskeeper:8080/api/v1/users";
  private static final String PREFERENCES =
      """
      {
        "id": "8f14e45f-ceea-467a-9c3b-5a0f4e1d2c3b",
        "latitude": 55.75,
        "longitude": 37.62,
        "timezone": "Europe/Moscow",
        "method": "MWL",
        "identities": [{"type": "TELEGRAM", "externalId": "123"}]
      }
      """;

  private MockRestServiceServer server;
  private UserClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    client = new UserClient(builder, BASE_URL);
  }

  @Test
  void readsStoredPreferencesByTelegramIdentity() {
    server
        .expect(requestTo(startsWith(BASE_URL + "/TELEGRAM/123")))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(PREFERENCES, MediaType.APPLICATION_JSON));

    var preferences = client.getPreferences(123L);

    server.verify();
    assertThat(preferences).isPresent();
    assertThat(preferences.get().latitude()).isEqualTo(55.75);
    assertThat(preferences.get().timezone()).isEqualTo("Europe/Moscow");
    assertThat(preferences.get().identities())
        .extracting(identity -> identity.type() + ":" + identity.externalId())
        .containsExactly("TELEGRAM:123");
  }

  @Test
  void returnsEmptyWhenTheUserHasNoPreferencesYet() {
    server
        .expect(requestTo(startsWith(BASE_URL + "/TELEGRAM/123")))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withStatus(HttpStatus.NOT_FOUND));

    assertThat(client.getPreferences(123L)).isEmpty();
    server.verify();
  }

  @Test
  void savesALocationAsAPartialUpdate() {
    server
        .expect(requestTo(startsWith(BASE_URL + "/TELEGRAM/123")))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(content().json("{\"latitude\": 55.75, \"longitude\": 37.62}"))
        .andRespond(withSuccess(PREFERENCES, MediaType.APPLICATION_JSON));

    var preferences = client.saveLocation(123L, 55.75, 37.62);

    server.verify();
    assertThat(preferences).isNotNull();
    assertThat(preferences.latitude()).isEqualTo(55.75);
  }

  @Test
  void savesOnlyTheCalculationMethod() {
    server
        .expect(requestTo(startsWith(BASE_URL + "/TELEGRAM/123")))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(content().json("{\"method\": \"UMM_AL_QURA\"}"))
        .andRespond(withSuccess(PREFERENCES, MediaType.APPLICATION_JSON));

    var preferences = client.setMethod(123L, PrayerTimesCalculationMethod.UMM_AL_QURA);

    server.verify();
    assertThat(preferences).isNotNull();
  }
}
