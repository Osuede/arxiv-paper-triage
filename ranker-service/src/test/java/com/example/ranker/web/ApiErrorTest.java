package com.example.ranker.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ApiErrorTest {

    @Test
    void keepsCodeAndMessage() {
        ApiError error = new ApiError("PAPER_NOT_FOUND", "No paper with id 'nope' is stored");

        assertThat(error.code()).isEqualTo("PAPER_NOT_FOUND");
        assertThat(error.message()).isEqualTo("No paper with id 'nope' is stored");
    }

    @Test
    void errorsWithTheSameValuesAreEqual() {
        assertThat(new ApiError("A", "b")).isEqualTo(new ApiError("A", "b"));
    }
}
