package com.example.collector.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ApiErrorTest {

    @Test
    void keepsCodeAndMessage() {
        ApiError error = new ApiError("CATEGORY_NOT_FOUND", "Category 'xx.YY' is not supported");

        assertThat(error.code()).isEqualTo("CATEGORY_NOT_FOUND");
        assertThat(error.message()).isEqualTo("Category 'xx.YY' is not supported");
    }

    @Test
    void errorsWithTheSameValuesAreEqual() {
        assertThat(new ApiError("A", "b")).isEqualTo(new ApiError("A", "b"));
    }
}
