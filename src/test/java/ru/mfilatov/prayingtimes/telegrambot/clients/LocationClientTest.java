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
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class LocationClientTest {

  private static final String BASE_URL = "http://timeskeeper:8080/api/location";

  private MockRestServiceServer server;
  private LocationClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    client = new LocationClient(builder, BASE_URL);
  }

  @Test
  void sendsCoordinatesAndDeserializesTheTimezone() {
    server
        .expect(requestTo(startsWith(BASE_URL + "/timezone")))
        .andExpect(queryParam("latitude", "55.75"))
        .andExpect(queryParam("longitude", "37.62"))
        .andRespond(
            withSuccess(
                """
                {"timezone": "Europe/Moscow", "offset": "+03:00"}
                """,
                MediaType.APPLICATION_JSON));

    var response = client.getTimezone(55.75, 37.62);

    server.verify();
    assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().timezone()).isEqualTo("Europe/Moscow");
    assertThat(response.getBody().offset()).isEqualTo("+03:00");
  }
}
