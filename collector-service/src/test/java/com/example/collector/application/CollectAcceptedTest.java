package com.example.collector.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CollectAcceptedTest {

    @Test
    void keepsEveryField() {
        CollectAccepted accepted = new CollectAccepted("f-1", "cs.LG", 3);

        assertThat(accepted.fetchId()).isEqualTo("f-1");
        assertThat(accepted.category()).isEqualTo("cs.LG");
        assertThat(accepted.published()).isEqualTo(3);
    }

    @Test
    void resultsWithTheSameValuesAreEqual() {
        assertThat(new CollectAccepted("f-1", "cs.LG", 3)).isEqualTo(new CollectAccepted("f-1", "cs.LG", 3));
    }
}
