package com.example.collector.domain;

/**
 * arXiv failed, sent an answer that cannot be read, or did not answer in time.
 * The web layer answers 502 UPSTREAM_UNAVAILABLE.
 */
public class UpstreamUnavailableException extends RuntimeException {

    public UpstreamUnavailableException(String message) {
        super(message);
    }

    public UpstreamUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
