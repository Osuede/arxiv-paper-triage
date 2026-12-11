package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InvalidQueryExceptionTest {

    @Test
    void keepsItsMessageAndIsUnchecked() {
        InvalidQueryException e = new InvalidQueryException("limit must be from 1 to 100, but was 0");

        assertThat(e).hasMessage("limit must be from 1 to 100, but was 0").isInstanceOf(RuntimeException.class);
    }
}
