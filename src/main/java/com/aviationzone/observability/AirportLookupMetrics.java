package com.aviationzone.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

@Component
public class AirportLookupMetrics {

    private static final String METRIC = "aviation.airport.lookup";

    private enum Outcome {
        SUCCESS("success"),
        NOT_FOUND("not_found"),
        INVALID_ICAO("invalid_icao"),
        UPSTREAM_FAILURE("upstream_failure");

        private final String tag;

        Outcome(String tag) {
            this.tag = tag;
        }

        String tag() {
            return tag;
        }
    }

    private final MeterRegistry registry;

    public AirportLookupMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @PostConstruct
    void registerCounters() {
        for (Outcome o : Outcome.values()) {
            Counter.builder(METRIC)
                    .tag("outcome", o.tag())
                    .description("Airport lookups by outcome")
                    .register(registry);
        }
    }

    public void recordSuccess() {
        increment(Outcome.SUCCESS);
    }

    public void recordNotFound() {
        increment(Outcome.NOT_FOUND);
    }

    public void recordInvalidIcao() {
        increment(Outcome.INVALID_ICAO);
    }

    public void recordUpstreamFailure() {
        increment(Outcome.UPSTREAM_FAILURE);
    }

    private void increment(Outcome outcome) {
        registry.counter(METRIC, "outcome", outcome.tag()).increment();
    }
}
