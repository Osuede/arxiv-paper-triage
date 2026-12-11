package com.example.collector.infrastructure;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.example.collector.domain.Paper;
import com.example.collector.domain.PaperSource;
import com.example.collector.domain.RateLimitedException;

/**
 * Decorator: adds the rate limit (FR-3, spec section 5) around another PaperSource without
 * changing it. At most one call per {@code minInterval}; every call attempt starts a new
 * window, including one that fails. A refused call does not move the window.
 */
public class RateLimitedPaperSource implements PaperSource {

    private final PaperSource delegate;
    private final Duration minInterval;
    private final Clock clock;
    private Instant lastCall; // guarded by this

    public RateLimitedPaperSource(PaperSource delegate, Duration minInterval, Clock clock) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.minInterval = Objects.requireNonNull(minInterval, "minInterval");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (minInterval.isNegative()) {
            throw new IllegalArgumentException("minInterval must not be negative, but was " + minInterval);
        }
    }

    @Override
    public List<Paper> latest(String category, int max) {
        reserveCall();
        return delegate.latest(category, max); // outside the lock: a slow arXiv must not block the check
    }

    /** Checks the window and records the call in one step, so two requests cannot both pass. */
    private synchronized void reserveCall() {
        Instant now = clock.instant();
        if (lastCall != null) {
            Duration sinceLastCall = Duration.between(lastCall, now);
            if (sinceLastCall.compareTo(minInterval) < 0) {
                throw new RateLimitedException(minInterval.minus(sinceLastCall));
            }
        }
        lastCall = now;
    }
}
