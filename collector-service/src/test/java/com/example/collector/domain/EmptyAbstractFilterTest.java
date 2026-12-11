package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EmptyAbstractFilterTest {

    private final EmptyAbstractFilter filter = new EmptyAbstractFilter();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\n", "\t \r\n "})
    void rejectsAMissingOrBlankAbstract(String summary) {
        assertThat(filter.accepts(TestPapers.withSummary(summary))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"We study ...", "  x  ", "\nAn abstract that starts on a new line"})
    void acceptsAnAbstractWithText(String summary) {
        assertThat(filter.accepts(TestPapers.withSummary(summary))).isTrue();
    }
}
