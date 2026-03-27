package com.aviationzone.domain.model;

public record AirportLookupPayload(Airport airport, ChartsBundle charts) {

    public AirportLookupPayload {
        charts = charts != null ? charts : ChartsBundle.empty();
    }
}
