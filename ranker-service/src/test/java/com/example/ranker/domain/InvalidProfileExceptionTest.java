package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InvalidProfileExceptionTest {

    @Test
    void keepsItsMessageAndIsUnchecked() {
        InvalidProfileException e = new InvalidProfileException("A profile needs at least 1 keyword");

        assertThat(e).hasMessage("A profile needs at least 1 keyword").isInstanceOf(RuntimeException.class);
    }
}
