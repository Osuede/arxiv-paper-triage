package com.example.ranker.domain;

/** A listing filter is out of range. The web layer answers 400 INVALID_QUERY. */
public class InvalidQueryException extends RuntimeException {

    public InvalidQueryException(String message) {
        super(message);
    }
}
