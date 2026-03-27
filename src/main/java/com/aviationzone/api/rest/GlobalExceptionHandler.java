package com.aviationzone.api.rest;

import com.aviationzone.api.dto.ErrorResponse;
import com.aviationzone.domain.exception.InvalidIcaoException;
import com.aviationzone.domain.exception.UpstreamRateLimitedException;
import com.aviationzone.domain.exception.UpstreamTransientException;
import com.aviationzone.domain.exception.UpstreamUnavailableException;
import com.aviationzone.observability.AirportLookupMetrics;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private final AirportLookupMetrics metrics;

    public GlobalExceptionHandler(AirportLookupMetrics metrics) {
        this.metrics = metrics;
    }

    @ExceptionHandler(InvalidIcaoException.class)
    public ResponseEntity<ErrorResponse> invalidIcao(
            InvalidIcaoException ex, HttpServletRequest request) {
        log.info("400 {} — {}", request.getRequestURI(), ex.getMessage());
        return ResponseEntity.badRequest()
                .body(errorBody("invalid_icao", ex.getMessage(), request.getRequestURI(), null));
    }

    @ExceptionHandler({UpstreamUnavailableException.class, UpstreamTransientException.class})
    public ResponseEntity<ErrorResponse> upstreamUnavailable(
            Exception ex, HttpServletRequest request) {
        metrics.recordUpstreamFailure();
        log.warn("503 on {} — {}", request.getRequestURI(), ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(errorBody("upstream_unavailable", ex.getMessage(), request.getRequestURI(), null));
    }

    @ExceptionHandler(UpstreamRateLimitedException.class)
    public ResponseEntity<ErrorResponse> rateLimited(
            UpstreamRateLimitedException ex, HttpServletRequest request) {
        metrics.recordUpstreamFailure();
        log.warn("429 on {} — {}", request.getRequestURI(), ex.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(
                        errorBody(
                                "upstream_rate_limited",
                                ex.getMessage(),
                                request.getRequestURI(),
                                ex.getRetryAfter()));
    }

    private static ErrorResponse errorBody(
            String code, String message, String path, String retryAfter) {
        return new ErrorResponse(code, message, path, retryAfter);
    }
}
