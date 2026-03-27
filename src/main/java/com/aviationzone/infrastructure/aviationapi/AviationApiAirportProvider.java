package com.aviationzone.infrastructure.aviationapi;

import com.aviationzone.domain.exception.UpstreamRateLimitedException;
import com.aviationzone.domain.exception.UpstreamTransientException;
import com.aviationzone.domain.exception.UpstreamUnavailableException;
import com.aviationzone.domain.model.AirportLookupPayload;
import com.aviationzone.domain.port.AirportInformationProvider;
import com.aviationzone.infrastructure.config.AviationApiProperties;
import com.aviationzone.infrastructure.config.AviationProviderProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.util.Locale;
import java.util.Optional;

@Slf4j
@Service
public class AviationApiAirportProvider implements AirportInformationProvider {

    private final RestClient restClient;
    private final AviationProviderProperties providerProperties;
    private final AviationApiJsonParser parser;
    private final ObjectMapper objectMapper;

    public AviationApiAirportProvider(
            @Qualifier("aviationApiRestClient") RestClient restClient,
            AviationProviderProperties providerProperties,
            ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.providerProperties = providerProperties;
        this.objectMapper = objectMapper;
        this.parser = new AviationApiJsonParser(objectMapper);
    }

    @Override
    @CircuitBreaker(name = "aviationApi", fallbackMethod = "findByIcaoFallback")
    @Retry(name = "aviationApi")
    public Optional<AirportLookupPayload> findByIcao(String icao) {
        AviationApiProperties cfg = providerProperties.getAviationApi();
        String path = buildRequestUri(cfg, icao);

        log.info("AviationAPI GET {} ({})", path, icao);

        try {
            ResponseEntity<String> response =
                    restClient
                            .get()
                            .uri(path)
                            .headers(
                                    h -> {
                                        if (StringUtils.hasText(cfg.getBearerToken())) {
                                            h.setBearerAuth(cfg.getBearerToken().trim());
                                        } else if (cfg.getApiKey() != null && !cfg.getApiKey().isBlank()) {
                                            h.set(cfg.getApiKeyHeader(), cfg.getApiKey());
                                        }
                                    })
                            .retrieve()
                            .toEntity(String.class);

            String body = response.getBody();
            if (body == null) {
                return Optional.empty();
            }

            return parseBody(body, icao, response.getHeaders());
        } catch (RestClientResponseException ex) {
            return mapHttpError(ex);
        } catch (RestClientException ex) {
            log.warn("Aviation API request failed for {}", icao, ex);
            throw new UpstreamUnavailableException("Failed to reach Aviation API", ex);
        } catch (IOException ex) {
            log.warn("couldn't parse Aviation API body for {}", icao, ex);
            throw new UpstreamUnavailableException("Failed to parse Aviation API response", ex);
        }
    }

    private static String buildRequestUri(AviationApiProperties cfg, String icao) {
        String template = cfg.getPathTemplate();
        if (template == null || template.isBlank()) {
            throw new IllegalStateException("aviation.aviation-api.path-template is required");
        }
        String qt = cfg.getQueryTemplate();
        if (StringUtils.hasText(qt)) {
            String base = template.startsWith("/") ? template : "/" + template;
            return base + "?" + qt.replace("{icao}", icao.toLowerCase(Locale.ROOT));
        }
        if (!template.contains("{icao}")) {
            throw new IllegalStateException("pathTemplate must contain {icao} when query-template is empty");
        }
        String p = template.replace("{icao}", icao.toUpperCase(Locale.ROOT));
        return p.startsWith("/") ? p : "/" + p;
    }

    private Optional<AirportLookupPayload> mapHttpError(RestClientResponseException ex) {
        int code = ex.getStatusCode().value();
        if (code == 404) {
            return Optional.empty();
        }
        if (code == 429) {
            throw new UpstreamRateLimitedException(
                    "Aviation API rate limit (HTTP 429)",
                    ex.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        }
        if (ex.getStatusCode().is5xxServerError()) {
            throw new UpstreamTransientException("Aviation API returned " + code);
        }
        throw new UpstreamUnavailableException("Aviation API client error: HTTP " + code);
    }

    private Optional<AirportLookupPayload> parseBody(String body, String icao, HttpHeaders responseHeaders)
            throws IOException {
        JsonNode root = objectMapper.readTree(body);

        if (root.isObject() && root.has("status") && "error".equalsIgnoreCase(root.path("status").asText())) {
            String statusCode = root.path("status_code").asText("");
            String message = root.path("message").asText("upstream error");
            String lower = message.toLowerCase();

            if ("404".equals(statusCode) || lower.contains("not found") || lower.contains("could not be found")) {
                return Optional.empty();
            }
            if ("429".equals(statusCode)) {
                throw new UpstreamRateLimitedException(
                        root.path("message").asText("rate limited"),
                        responseHeaders.getFirst(HttpHeaders.RETRY_AFTER));
            }
            throw new UpstreamUnavailableException(message);
        }

        Optional<AirportLookupPayload> out = parser.parseFullResponse(body, icao);
        if (out.isEmpty()) {
            log.warn("parsed JSON but no airport for {} — check response shape", icao);
        }
        return out;
    }

    @SuppressWarnings("unused")
    private Optional<AirportLookupPayload> findByIcaoFallback(String icao, Throwable cause) {
        log.warn("circuit open / failing for " + icao, cause);
        throw new UpstreamUnavailableException(
                "Aviation API is temporarily unavailable; please retry later", cause);
    }
}
