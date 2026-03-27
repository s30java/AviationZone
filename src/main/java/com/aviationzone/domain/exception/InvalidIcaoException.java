package com.aviationzone.domain.exception;

public class InvalidIcaoException extends RuntimeException {

    public InvalidIcaoException(String message) {
        super(message);
    }
}
