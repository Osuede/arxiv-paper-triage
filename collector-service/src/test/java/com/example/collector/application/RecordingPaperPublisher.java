package com.example.collector.application;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Test double for the PaperPublisher port: remembers every event it publishes and can be
 * told to fail from the n-th publish on, to model Kafka stopping mid-fetch.
 */
public class RecordingPaperPublisher implements PaperPublisher {

    private final List<PaperFetched> published = new CopyOnWriteArrayList<>();
    private final AtomicInteger attempts = new AtomicInteger();
    private volatile int failFromAttempt = Integer.MAX_VALUE;
    private volatile RuntimeException failure;

    /** Attempt {@code attempt} (counting from 1) and every later one throws {@code failure}. */
    public RecordingPaperPublisher failingFrom(int attempt, RuntimeException failure) {
        this.failFromAttempt = attempt;
        this.failure = failure;
        return this;
    }

    public List<PaperFetched> published() {
        return List.copyOf(published);
    }

    @Override
    public void publish(PaperFetched event) {
        if (attempts.incrementAndGet() >= failFromAttempt) {
            throw failure;
        }
        published.add(event);
    }
}
