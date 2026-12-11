package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InvalidMaxExceptionTest {

    @Test
    void keepsTheMessage() {
        InvalidMaxException e = new InvalidMaxException("max must be from 1 to 50, but was 0");

        assertThat(e).hasMessage("max must be from 1 to 50, but was 0");
    }

    @Test
    void isUnchecked() {
        assertThat(new InvalidMaxException("bad max")).isInstanceOf(RuntimeException.class);
    }
}
