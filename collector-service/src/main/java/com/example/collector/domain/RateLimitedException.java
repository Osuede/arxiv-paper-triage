package com.example.collector.domain;

import java.time.Duration;
import java.util.Objects;

/**
 * arXiv was called too recently (spec section 5, rate limit). The web layer answers
 * 429 RATE_LIMITED with a {@code Retry-After} header of {@link #retryAfterSeconds()}.
 */
public class RateLimitedException extends RuntimeException {

    private final Duration retryAfter;

    /** @param retryAfter how long until arXiv may be called again; must be positive */
    public RateLimitedException(Duration retryAfter) {
        super("arXiv may be called again in " + secondsRoundedUp(requirePositive(retryAfter)) + " s");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }

    /** The wait in whole seconds, rounded up, as the Retry-After header needs it. */
    public long retryAfterSeconds() {
        return secondsRoundedUp(retryAfter);
    }

    private static Duration requirePositive(Duration retryAfter) {
        Objects.requireNonNull(retryAfter, "retryAfter");
        if (retryAfter.isZero() || retryAfter.isNegative()) {
            throw new IllegalArgumentException("retryAfter must be positive, but was " + retryAfter);
        }
        return retryAfter;
    }

    private static long secondsRoundedUp(Duration duration) {
        long seconds = duration.getSeconds();
        return duration.getNano() > 0 ? seconds + 1 : seconds;
    }
}
