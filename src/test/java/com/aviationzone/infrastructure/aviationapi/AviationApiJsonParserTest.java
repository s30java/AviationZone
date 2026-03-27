package com.aviationzone.infrastructure.aviationapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AviationApiJsonParserTest {

    private final AviationApiJsonParser parser = new AviationApiJsonParser(new ObjectMapper());

    @Test
    void parsesV2ChartsAirportData() throws Exception {
        String json =
                """
                {
                  "airport_data": {
                    "city": "ATLANTA",
                    "state_abbr": "GA",
                    "country": "USA",
                    "icao_ident": "KATL",
                    "faa_ident": "ATL",
                    "airport_name": "HARTSFIELD/JACKSON ATLANTA INTL",
                    "is_military": false
                  },
                  "charts": {
                    "general": [
                      {
                        "chart_name": "TAKEOFF MINIMUMS",
                        "chart_sequence": "10100",
                        "pdf_name": "se4to.pdf",
                        "pdf_url": "https://charts-v2.aviationapi.com/260319/se4to.pdf",
                        "did_change": false
                      }
                    ]
                  }
                }
                """;

        assertThat(parser.parseFullResponse(json, "KATL"))
                .isPresent()
                .get()
                .satisfies(
                        p -> {
                            assertThat(p.airport().getIcao()).isEqualTo("KATL");
                            assertThat(p.airport().getIata()).isEqualTo("ATL");
                            assertThat(p.airport().getName()).contains("ATLANTA");
                            assertThat(p.airport().getRegion()).isEqualTo("GA");
                            assertThat(p.airport().getMilitary()).isFalse();
                            assertThat(p.charts().categories()).containsKey("general");
                            assertThat(p.charts().categories().get("general")).hasSize(1);
                            assertThat(p.charts().categories().get("general").get(0).chartName())
                                    .isEqualTo("TAKEOFF MINIMUMS");
                        });
    }

    @Test
    void parsesNestedAirportsArray() throws Exception {
        String json =
                """
                {
                  "status": "ok",
                  "airports": [
                    {
                      "icao": "KATL",
                      "name": "Hartsfield-Jackson Atlanta International Airport",
                      "city": "Atlanta"
                    }
                  ]
                }
                """;

        assertThat(parser.parseFullResponse(json, "KATL"))
                .isPresent()
                .get()
                .satisfies(
                        p -> {
                            assertThat(p.airport().getIcao()).isEqualTo("KATL");
                            assertThat(p.airport().getName()).contains("Atlanta");
                            assertThat(p.charts().categories()).isEmpty();
                        });
    }
}
