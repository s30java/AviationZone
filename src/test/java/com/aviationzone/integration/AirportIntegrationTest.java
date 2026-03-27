package com.aviationzone.integration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.github.tomakehurst.wiremock.WireMockServer;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AirportIntegrationTest {

    private static final WireMockServer WIRE_MOCK =
            new WireMockServer(wireMockConfig().dynamicPort());

    static {
        WIRE_MOCK.start();
    }

    @DynamicPropertySource
    static void wireMockProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "aviation.aviation-api.base-url",
                () -> "http://localhost:" + WIRE_MOCK.port());
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private MeterRegistry meterRegistry;

    @BeforeEach
    void resetWireMock() {
        WIRE_MOCK.resetAll();
    }

    @AfterAll
    static void stopWireMock() {
        WIRE_MOCK.stop();
    }

    @Test
    void returnsAirportJsonWhenUpstreamReturnsOk() {
        WIRE_MOCK.stubFor(
                get(urlPathEqualTo("/v2/charts"))
                        .withQueryParam("airport", equalTo("kjfk"))
                        .withQueryParam("airac", equalTo("0"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {
                                                  "airport_data": {
                                                    "city": "NEW YORK",
                                                    "state_abbr": "NY",
                                                    "country": "USA",
                                                    "icao_ident": "KJFK",
                                                    "faa_ident": "JFK",
                                                    "airport_name": "JOHN F KENNEDY INTL",
                                                    "is_military": false
                                                  },
                                                  "charts": {
                                                    "airport_diagram": [
                                                      {
                                                        "chart_name": "AIRPORT DIAGRAM",
                                                        "pdf_url": "https://charts-v2.aviationapi.com/x/ad.pdf",
                                                        "did_change": false
                                                      }
                                                    ]
                                                  }
                                                }
                                                """)));

        ResponseEntity<String> response =
                restTemplate.getForEntity(
                        "http://localhost:" + port + "/api/v1/airports/KJFK", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("KJFK");
        assertThat(response.getBody()).contains("KENNEDY");
        assertThat(response.getBody()).contains("airport_diagram");
        assertThat(response.getBody()).contains("AIRPORT DIAGRAM");

        assertThat(
                        meterRegistry
                                .counter("aviation.airport.lookup", "outcome", "success")
                                .count())
                .isPositive();
    }

    @Test
    void returnsNotFoundWhenUpstreamHasNoAirport() {
        WIRE_MOCK.stubFor(
                get(urlPathEqualTo("/v2/charts"))
                        .withQueryParam("airport", equalTo("xxxx"))
                        .withQueryParam("airac", equalTo("0"))
                        .willReturn(
                                aResponse()
                                        .withStatus(404)
                                        .withHeader("Content-Type", "application/json")));

        ResponseEntity<String> response =
                restTemplate.getForEntity(
                        "http://localhost:" + port + "/api/v1/airports/XXXX", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(
                        meterRegistry
                                .counter("aviation.airport.lookup", "outcome", "not_found")
                                .count())
                .isPositive();
    }

    @Test
    void returnsBadRequestForInvalidIcao() {
        ResponseEntity<String> response =
                restTemplate.getForEntity(
                        "http://localhost:" + port + "/api/v1/airports/ABC", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("invalid_icao");
        assertThat(
                        meterRegistry
                                .counter("aviation.airport.lookup", "outcome", "invalid_icao")
                                .count())
                .isPositive();
    }
}
