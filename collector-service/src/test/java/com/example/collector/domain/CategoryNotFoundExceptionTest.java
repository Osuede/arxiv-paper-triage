package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CategoryNotFoundExceptionTest {

    @Test
    void carriesTheCategoryAndSaysWhatIsWrong() {
        CategoryNotFoundException e = new CategoryNotFoundException("xx.YY");

        assertThat(e.category()).isEqualTo("xx.YY");
        assertThat(e).hasMessage("Category 'xx.YY' is not supported");
    }

    @Test
    void isUnchecked() {
        assertThat(new CategoryNotFoundException("xx.YY")).isInstanceOf(RuntimeException.class);
    }
}
