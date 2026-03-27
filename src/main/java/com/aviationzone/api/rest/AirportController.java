package com.aviationzone.api.rest;

import com.aviationzone.api.dto.AirportResponse;
import com.aviationzone.application.AirportLookupService;
import com.aviationzone.domain.model.AirportLookupPayload;
import com.aviationzone.infrastructure.config.AviationProviderProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Optional;

@Slf4j
@RestController
@RequestMapping("/api/v1/airports")
public class AirportController {

    private final AirportLookupService airportLookupService;
    private final AviationProviderProperties providerProperties;

    public AirportController(
            AirportLookupService airportLookupService,
            AviationProviderProperties providerProperties) {
        this.airportLookupService = airportLookupService;
        this.providerProperties = providerProperties;
    }

    @GetMapping("/{icao}")
    public ResponseEntity<AirportResponse> getByIcao(@PathVariable String icao) {
        Optional<AirportLookupPayload> lookup = airportLookupService.findByIcao(icao);
        if (lookup.isEmpty()) {
            log.info("404 for {}", icao);
            return ResponseEntity.notFound().build();
        }

        AirportResponse body =
                AirportResponse.from(
                        lookup.get(),
                        providerProperties.getActiveProviderName(),
                        Instant.now());
        return ResponseEntity.ok(body);
    }
}
