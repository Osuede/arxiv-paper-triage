package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RankedPaperTest {

    private static final Paper PAPER = TestPapers.withId("2612.00001");

    @Test
    void keepsThePaperAndItsScore() {
        RankedPaper ranked = new RankedPaper(PAPER, 0.75);

        assertThat(ranked.paper()).isEqualTo(PAPER);
        assertThat(ranked.score()).isEqualTo(0.75);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 1.0})
    void acceptsTheEndsOfTheRange(double score) {
        assertThat(new RankedPaper(PAPER, score).score()).isEqualTo(score);
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsAScoreOutsideZeroToOne(double score) {
        assertThatThrownBy(() -> new RankedPaper(PAPER, score))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("score must be from 0 to 1, but was " + score);
    }

    @Test
    void rejectsAMissingPaper() {
        assertThatThrownBy(() -> new RankedPaper(null, 0.5))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("paper");
    }
}
