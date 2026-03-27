package com.aviationzone.api.dto;

import com.aviationzone.domain.model.Airport;
import com.aviationzone.domain.model.AirportLookupPayload;
import com.aviationzone.domain.model.ChartEntry;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AirportResponse(
        String icao,
        String iata,
        String name,
        String city,
        String region,
        String country,
        String timezone,
        Double latitude,
        Double longitude,
        Integer elevationFeet,
        Boolean military,
        Map<String, List<ChartReferenceResponse>> charts,
        String dataSource,
        Instant retrievedAt) {

    public static AirportResponse from(
            AirportLookupPayload payload, String dataSource, Instant retrievedAt) {
        Airport a = payload.airport();
        Map<String, List<ChartReferenceResponse>> chartsJson = new LinkedHashMap<>();
        for (Map.Entry<String, List<ChartEntry>> e : payload.charts().categories().entrySet()) {
            List<ChartReferenceResponse> refs = new ArrayList<>();
            for (ChartEntry row : e.getValue()) {
                refs.add(ChartReferenceResponse.from(row));
            }
            chartsJson.put(e.getKey(), refs);
        }
        return new AirportResponse(
                a.getIcao(),
                a.getIata(),
                a.getName(),
                a.getCity(),
                a.getRegion(),
                a.getCountry(),
                a.getTimezone(),
                a.getLatitude(),
                a.getLongitude(),
                a.getElevationFeet(),
                a.getMilitary(),
                chartsJson.isEmpty() ? null : chartsJson,
                dataSource,
                retrievedAt);
    }
}
