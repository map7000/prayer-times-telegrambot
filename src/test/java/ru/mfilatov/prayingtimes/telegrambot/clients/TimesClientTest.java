/*
* Copyright 2025 Mikhail Filatov
* SPDX-License-Identifier: Apache-2.0
*/
package ru.mfilatov.prayingtimes.telegrambot.clients;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.MockRestServiceServer;
import ru.mfilatov.prayingtimes.models.PrayerTimesCalculationMethod;
import ru.mfilatov.prayingtimes.models.dto.PrayerTimesResponse;

class TimesClientTest {

  private static final String BASE_URL = "http://timeskeeper:8080/api/v1/prayer-times";

  private MockRestServiceServer server;
  private TimesClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    client = new TimesClient(builder, BASE_URL);
  }

  @Test
  void sendsAllQueryParametersAndDeserializesTheResponse() {
    server
        .expect(requestTo(startsWith(BASE_URL + "/getTimes")))
        .andExpect(queryParam("date", "2026-12-01"))
        .andExpect(queryParam("latitude", "55.75"))
        .andExpect(queryParam("longitude", "37.62"))
        .andExpect(queryParam("method", "UMM_AL_QURA"))
        .andExpect(queryParam("timezone", "Europe/Moscow"))
        .andRespond(
            withSuccess(
                """
                {
                  "status": "success",
                  "data": {
                    "imsak": "06:17",
                    "fajr": "06:17",
                    "sunrise": "08:35",
                    "dhuhr": "12:18",
                    "asr": "13:46",
                    "sunset": "16:02",
                    "maghrib": "16:02",
                    "isha": "18:12",
                    "midnight": "00:18"
                  },
                  "request": {
                    "date": "2026-12-01",
                    "coordinates": [55.75, 37.62],
                    "method": "UMM_AL_QURA",
                    "timezone": "Europe/Moscow"
                  }
                }
                """,
                MediaType.APPLICATION_JSON));

    var response =
        client.getTimes(
            "2026-12-01",
            55.75,
            37.62,
            PrayerTimesCalculationMethod.UMM_AL_QURA,
            "Europe/Moscow");

    server.verify();
    assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    PrayerTimesResponse body = response.getBody();
    assertThat(body).isNotNull();
    assertThat(body.status()).isEqualTo("success");
    assertThat(body.data().fajr()).isEqualTo("06:17");
    assertThat(body.request().method()).isEqualTo("UMM_AL_QURA");
    assertThat(body.request().coordinates()).containsExactly(55.75, 37.62);
  }
}
