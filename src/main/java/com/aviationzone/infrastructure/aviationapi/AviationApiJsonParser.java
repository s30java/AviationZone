package com.aviationzone.infrastructure.aviationapi;

import com.aviationzone.domain.exception.UpstreamRateLimitedException;
import com.aviationzone.domain.exception.UpstreamUnavailableException;
import com.aviationzone.domain.model.Airport;
import com.aviationzone.domain.model.AirportLookupPayload;
import com.aviationzone.domain.model.ChartEntry;
import com.aviationzone.domain.model.ChartsBundle;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;

public final class AviationApiJsonParser {

    private final ObjectMapper objectMapper;

    public AviationApiJsonParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<AirportLookupPayload> parseFullResponse(String jsonBody, String requestedIcao)
            throws IOException {
        return parseFullResponse(objectMapper.readTree(jsonBody), requestedIcao);
    }

    public Optional<AirportLookupPayload> parseFullResponse(JsonNode root, String requestedIcao) {
        Optional<Airport> airport = parseAirportNode(root, requestedIcao);
        ChartsBundle charts = parseChartsNode(root.path("charts"));
        if (airport.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new AirportLookupPayload(airport.get(), charts));
    }

    public boolean isErrorEnvelope(JsonNode root) {
        return root.isObject()
                && root.has("status")
                && "error".equalsIgnoreCase(root.path("status").asText());
    }

    /**
     * Handles AviationAPI-style {@code status: "error"} payloads. Not found → empty; 429 / other → throw.
     */
    public Optional<AirportLookupPayload> resolveErrorEnvelope(JsonNode root, HttpHeaders responseHeaders) {
        String statusCode = root.path("status_code").asText("");
        String message = root.path("message").asText("upstream error");
        String lower = message.toLowerCase();

        if ("404".equals(statusCode)
                || lower.contains("not found")
                || lower.contains("could not be found")) {
            return Optional.empty();
        }
        if ("429".equals(statusCode)) {
            throw new UpstreamRateLimitedException(
                    root.path("message").asText("rate limited"),
                    responseHeaders.getFirst(HttpHeaders.RETRY_AFTER));
        }
        throw new UpstreamUnavailableException(message);
    }

    Optional<Airport> parseAirportNode(JsonNode root, String requestedIcao) {
        JsonNode data = root.path("data");
        if (!data.isMissingNode() && !data.isNull()) {
            root = data;
        }
        if (root.has("airport_data") && root.path("airport_data").isObject()) {
            root = root.path("airport_data");
        } else {
            root = unwrapNamedContainers(root);
        }
        if (root.isArray() && root.size() > 0) {
            root = root.get(0);
        }
        if (!root.isObject()) {
            return Optional.empty();
        }
        return buildAirportFromNode(root, requestedIcao);
    }

    private Optional<Airport> buildAirportFromNode(JsonNode root, String requestedIcao) {
        String icao =
                firstNonBlank(
                        text(root, "icao"),
                        text(root, "icao_ident"),
                        text(root, "icao_code"),
                        text(root, "ICAO"),
                        text(root, "ident"),
                        text(root, "gps_code"),
                        requestedIcao);
        if (icao.isEmpty()) {
            return Optional.empty();
        }
        Airport airport =
                new Airport(
                        icao.toUpperCase(),
                        firstNullable(
                                text(root, "iata"),
                                text(root, "iata_code"),
                                text(root, "faa_ident"),
                                text(root, "IATA")),
                        firstNullable(
                                text(root, "name"),
                                text(root, "airport_name"),
                                text(root, "airport")),
                        firstNullable(text(root, "city"), text(root, "municipality")),
                        firstNullable(
                                text(root, "state"),
                                text(root, "region"),
                                text(root, "state_abbr"),
                                text(root, "state_full")),
                        firstNullable(text(root, "country"), text(root, "country_name")),
                        firstNullable(text(root, "timezone"), text(root, "tz")),
                        readDouble(
                                root,
                                "latitude",
                                "lat",
                                "latitude_deg",
                                "latitudeDecimal"),
                        readDouble(
                                root,
                                "longitude",
                                "lon",
                                "longitude_deg",
                                "longitudeDecimal"),
                        readInt(root, "elevationFeet", "elevation_ft", "elevation", "elev"),
                        readBoolean(root, "is_military"));
        return Optional.of(airport);
    }

    private ChartsBundle parseChartsNode(JsonNode chartsNode) {
        if (chartsNode == null || chartsNode.isMissingNode() || !chartsNode.isObject()) {
            return ChartsBundle.empty();
        }
        Map<String, List<ChartEntry>> map = new LinkedHashMap<>();
        Iterator<Entry<String, JsonNode>> it = chartsNode.fields();
        while (it.hasNext()) {
            Entry<String, JsonNode> entry = it.next();
            String key = entry.getKey();
            JsonNode val = entry.getValue();
            if (!val.isArray()) {
                continue;
            }
            List<ChartEntry> list = new ArrayList<>();
            for (JsonNode item : val) {
                if (item.isObject()) {
                    list.add(parseChartEntry(item));
                }
            }
            map.put(key, List.copyOf(list));
        }
        return new ChartsBundle(map);
    }

    private static ChartEntry parseChartEntry(JsonNode o) {
        return new ChartEntry(
                emptyToNull(text(o, "chart_name")),
                emptyToNull(text(o, "chart_sequence")),
                emptyToNull(text(o, "pdf_name")),
                emptyToNull(text(o, "pdf_url")),
                readBoolean(o, "did_change"),
                emptyToNull(text(o, "change_pdf_name")),
                emptyToNull(text(o, "change_pdf_url")));
    }

    private static String emptyToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }

    private static Boolean readBoolean(JsonNode n, String field) {
        JsonNode v = n.path(field);
        if (v.isMissingNode() || v.isNull()) {
            return null;
        }
        if (v.isBoolean()) {
            return v.booleanValue();
        }
        return null;
    }

    private static JsonNode unwrapNamedContainers(JsonNode root) {
        if (root == null || root.isMissingNode()) {
            return root;
        }
        String[] keys = {
            "airport_data", "airports", "airport", "results", "result", "payload", "item"
        };
        for (String key : keys) {
            JsonNode n = root.path(key);
            if (n.isArray() && n.size() > 0) {
                return n.get(0);
            }
            if (n.isObject() && !n.isEmpty()) {
                return n;
            }
        }
        return root;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isMissingNode() || v.isNull() ? "" : v.asText("");
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "";
    }

    private static String firstNullable(String... values) {
        String s = firstNonBlank(values);
        return s.isEmpty() ? null : s;
    }

    private static Double readDouble(JsonNode root, String... fields) {
        for (String f : fields) {
            JsonNode n = root.path(f);
            if (n.isNumber()) {
                return n.doubleValue();
            }
            if (n.isTextual()) {
                try {
                    return Double.parseDouble(n.asText().trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }

    private static Integer readInt(JsonNode root, String... fields) {
        for (String f : fields) {
            JsonNode n = root.path(f);
            if (n.isIntegralNumber()) {
                return n.intValue();
            }
            if (n.isNumber()) {
                return (int) n.doubleValue();
            }
            if (n.isTextual()) {
                try {
                    return Integer.parseInt(n.asText().trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }
}
