package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RateLimitedExceptionTest {

    @Test
    void keepsTheExactWait() {
        RateLimitedException e = new RateLimitedException(Duration.ofMillis(1200));

        assertThat(e.retryAfter()).isEqualTo(Duration.ofMillis(1200));
    }

    @ParameterizedTest
    @CsvSource({
            "PT3S,     3",
            "PT2S,     2",
            "PT1.2S,   2",
            "PT2.999S, 3",
            "PT0.001S, 1"
    })
    void roundsTheWaitUpToWholeSeconds(Duration retryAfter, long expectedSeconds) {
        assertThat(new RateLimitedException(retryAfter).retryAfterSeconds()).isEqualTo(expectedSeconds);
    }

    @Test
    void theMessageSaysHowLongToWait() {
        assertThat(new RateLimitedException(Duration.ofMillis(1200)))
                .hasMessage("arXiv may be called again in 2 s");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PT0S", "PT-1S"})
    void rejectsAWaitThatIsNotPositive(Duration retryAfter) {
        assertThatThrownBy(() -> new RateLimitedException(retryAfter))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAMissingWait() {
        assertThatThrownBy(() -> new RateLimitedException(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void isUnchecked() {
        assertThat(new RateLimitedException(Duration.ofSeconds(1))).isInstanceOf(RuntimeException.class);
    }
}
