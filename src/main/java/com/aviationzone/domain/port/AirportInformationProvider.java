package com.aviationzone.domain.port;

import com.aviationzone.domain.model.AirportLookupPayload;

import java.util.Optional;

public interface AirportInformationProvider {

    Optional<AirportLookupPayload> findByIcao(String icao);
}
