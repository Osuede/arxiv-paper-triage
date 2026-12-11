package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WithdrawnFilterTest {

    private final WithdrawnFilter filter = new WithdrawnFilter();

    @ParameterizedTest
    @ValueSource(strings = {
            "This paper has been withdrawn by the author.",
            "THIS PAPER HAS BEEN WITHDRAWN",
            "This paper Has Been Withdrawn due to an error in Lemma 2.",
            "This paper has been\n  withdrawn by the authors.",
            "has\tbeen   withdrawn"
    })
    void rejectsAWithdrawnPaperWhateverTheCaseAndLineBreaks(String summary) {
        assertThat(filter.accepts(TestPapers.withSummary(summary))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "We study withdrawal effects in markets.",
            "An earlier claim has been revised.",
            // The rule matches the exact phrase only (spec section 5).
            "The authors withdrew this paper."
    })
    void acceptsAPaperThatIsNotWithdrawn(String summary) {
        assertThat(filter.accepts(TestPapers.withSummary(summary))).isTrue();
    }

    @Test
    void leavesAMissingAbstractToEmptyAbstractFilter() {
        assertThat(filter.accepts(TestPapers.withSummary(null))).isTrue();
    }
}
