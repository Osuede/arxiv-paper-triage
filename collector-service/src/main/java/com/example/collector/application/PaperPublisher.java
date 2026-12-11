package com.example.collector.application;

/**
 * Port: where accepted papers are published. KafkaPaperPublisher is the adapter.
 */
public interface PaperPublisher {

    /**
     * Publishes one event and returns once it is acknowledged.
     *
     * @throws com.example.collector.domain.PublishFailedException if it is not acknowledged in time
     */
    void publish(PaperFetched event);
}
