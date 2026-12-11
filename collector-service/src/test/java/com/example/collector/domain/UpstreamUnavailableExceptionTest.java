package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;

class UpstreamUnavailableExceptionTest {

    @Test
    void keepsTheMessage() {
        UpstreamUnavailableException e = new UpstreamUnavailableException("arXiv answered 503");

        assertThat(e).hasMessage("arXiv answered 503").hasNoCause();
    }

    @Test
    void keepsTheMessageAndTheCause() {
        IOException cause = new IOException("connection reset");

        UpstreamUnavailableException e = new UpstreamUnavailableException("arXiv could not be reached", cause);

        assertThat(e).hasMessage("arXiv could not be reached").hasCause(cause);
    }

    @Test
    void isUnchecked() {
        assertThat(new UpstreamUnavailableException("down")).isInstanceOf(RuntimeException.class);
    }
}
