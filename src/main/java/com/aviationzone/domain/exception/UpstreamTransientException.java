package com.aviationzone.domain.exception;

public class UpstreamTransientException extends RuntimeException {

    public UpstreamTransientException(String message) {
        super(message);
    }
}
