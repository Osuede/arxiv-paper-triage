package com.example.ranker.domain;

/** The profile breaks a rule of spec section 5. The web layer answers 400 INVALID_PROFILE. */
public class InvalidProfileException extends RuntimeException {

    public InvalidProfileException(String message) {
        super(message);
    }
}
