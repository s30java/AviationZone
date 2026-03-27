package com.aviationzone.application;

import com.aviationzone.domain.exception.InvalidIcaoException;
import com.aviationzone.domain.model.AirportLookupPayload;
import com.aviationzone.domain.port.AirportInformationProvider;
import com.aviationzone.observability.AirportLookupMetrics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Slf4j
@Service
public class AirportLookupService {

    private static final Pattern ICAO = Pattern.compile("^[A-Z]{4}$");

    private final AirportInformationProvider airportInformationProvider;
    private final AirportLookupMetrics metrics;

    public AirportLookupService(
            AirportInformationProvider airportInformationProvider,
            AirportLookupMetrics metrics) {
        this.airportInformationProvider = airportInformationProvider;
        this.metrics = metrics;
    }

    public Optional<AirportLookupPayload> findByIcao(String rawIcao) {
        String icao = rawIcao == null ? "" : rawIcao.trim().toUpperCase();
        if (!ICAO.matcher(icao).matches()) {
            metrics.recordInvalidIcao();
            log.info("invalid ICAO string: {}", rawIcao);
            throw new InvalidIcaoException(
                    "ICAO must be exactly four Latin letters (e.g. KJFK); got: " + rawIcao);
        }

        Optional<AirportLookupPayload> fromProvider = airportInformationProvider.findByIcao(icao);
        if (fromProvider.isEmpty()) {
            metrics.recordNotFound();
        } else {
            metrics.recordSuccess();
        }
        return fromProvider;
    }
}
