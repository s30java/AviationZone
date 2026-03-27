package com.aviationzone.infrastructure.config;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AviationApiProperties {

    private String baseUrl = "https://api-v2.aviationapi.com";
    private String pathTemplate = "/v2/charts";
    private String queryTemplate = "airport={icao}&airac=0";
    private String apiKeyHeader = "X-API-Key";
    private String apiKey = "";
    private String bearerToken = "";
    private int connectTimeoutMs = 3_000;
    private int readTimeoutMs = 5_000;
}
