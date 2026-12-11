package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * PaperSource is an interface with no code of its own. These tests pin down the fake
 * implementation that the application and acceptance tests rely on.
 */
class FakePaperSourceTest {

    @Test
    void startsWithNoPapersAndNoCalls() {
        FakePaperSource source = new FakePaperSource();

        assertThat(source.callCount()).isZero();
        assertThat(source.latest("cs.LG", 20)).isEmpty();
    }

    @Test
    void returnsTheGivenPapersButNeverMoreThanMax() {
        Paper first = TestPapers.withId("2612.00001");
        Paper second = TestPapers.withId("2612.00002");
        Paper third = TestPapers.withId("2612.00003");
        PaperSource source = new FakePaperSource().returning(first, second, third);

        assertThat(source.latest("cs.LG", 20)).containsExactly(first, second, third);
        assertThat(source.latest("cs.LG", 2)).containsExactly(first, second);
    }

    @Test
    void remembersEveryCall() {
        FakePaperSource source = new FakePaperSource();

        source.latest("cs.LG", 5);
        source.latest("stat.ML", 7);

        assertThat(source.callCount()).isEqualTo(2);
        assertThat(source.requestedCategories()).containsExactly("cs.LG", "stat.ML");
        assertThat(source.requestedMaxes()).containsExactly(5, 7);
    }

    @Test
    void resetForgetsPapersFailureAndCalls() {
        FakePaperSource source = new FakePaperSource()
                .returning(TestPapers.withId("2612.00001"))
                .failingWith(new UpstreamUnavailableException("down"));
        assertThatThrownBy(() -> source.latest("cs.LG", 5)).isInstanceOf(UpstreamUnavailableException.class);

        source.reset();

        assertThat(source.callCount()).isZero();
        assertThat(source.requestedMaxes()).isEmpty();
        assertThat(source.latest("cs.LG", 5)).isEmpty();
    }

    @Test
    void throwsTheGivenFailureAndStillCountsTheCall() {
        UpstreamUnavailableException failure = new UpstreamUnavailableException("arXiv did not answer");
        FakePaperSource source = new FakePaperSource().failingWith(failure);

        assertThatThrownBy(() -> source.latest("cs.LG", 5)).isSameAs(failure);
        assertThat(source.callCount()).isEqualTo(1);
    }
}
