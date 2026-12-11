package com.example.collector.domain;

/**
 * Kafka did not acknowledge a published event in time. Events acknowledged before the
 * failure stay published (spec UC-1, 6a). The web layer answers 503 PUBLISH_FAILED.
 */
public class PublishFailedException extends RuntimeException {

    public PublishFailedException(String message) {
        super(message);
    }

    public PublishFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
