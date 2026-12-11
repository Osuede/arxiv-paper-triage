package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;

class PublishFailedExceptionTest {

    @Test
    void keepsTheMessage() {
        PublishFailedException e = new PublishFailedException("Kafka did not acknowledge in time");

        assertThat(e).hasMessage("Kafka did not acknowledge in time").hasNoCause();
    }

    @Test
    void keepsTheMessageAndTheCause() {
        TimeoutException cause = new TimeoutException("5 s");

        PublishFailedException e = new PublishFailedException("Kafka did not acknowledge in time", cause);

        assertThat(e).hasMessage("Kafka did not acknowledge in time").hasCause(cause);
    }

    @Test
    void isUnchecked() {
        assertThat(new PublishFailedException("failed")).isInstanceOf(RuntimeException.class);
    }
}
