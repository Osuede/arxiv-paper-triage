package com.example.collector.domain;

/** The requested number of papers is outside 1 to 50. The web layer answers 400 INVALID_MAX. */
public class InvalidMaxException extends RuntimeException {

    public InvalidMaxException(String message) {
        super(message);
    }
}
