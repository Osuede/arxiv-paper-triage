package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PaperRelevantEventTest {

    @Test
    void carriesTheRankedPaper() {
        RankedPaper paper = new RankedPaper(TestPapers.withId("2612.00001"), 0.75);

        assertThat(new PaperRelevantEvent(paper).paper()).isEqualTo(paper);
    }

    @Test
    void rejectsAMissingPaper() {
        assertThatThrownBy(() -> new PaperRelevantEvent(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("paper");
    }
}
