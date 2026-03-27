package com.aviationzone.domain.exception;

import lombok.Getter;

@Getter
public class UpstreamRateLimitedException extends RuntimeException {

    private final String retryAfter;

    public UpstreamRateLimitedException(String message, String retryAfter) {
        super(message);
        this.retryAfter = retryAfter;
    }
}
