package com.example.collector.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.example.collector.domain.FakePaperSource;
import com.example.collector.domain.Paper;
import com.example.collector.domain.RateLimitedException;
import com.example.collector.domain.TestPapers;
import com.example.collector.domain.UpstreamUnavailableException;

class RateLimitedPaperSourceTest {

    private static final Duration THREE_SECONDS = Duration.ofSeconds(3);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-11T10:00:00Z"));
    private final FakePaperSource arxiv = new FakePaperSource().returning(TestPapers.withId("2612.00001"));
    private final RateLimitedPaperSource source = new RateLimitedPaperSource(arxiv, THREE_SECONDS, clock);

    @Test
    void theFirstCallGoesThroughUnchanged() {
        List<Paper> papers = source.latest("cs.LG", 5);

        assertThat(papers).extracting(Paper::paperId).containsExactly("2612.00001");
        assertThat(arxiv.requestedCategories()).containsExactly("cs.LG");
        assertThat(arxiv.requestedMaxes()).containsExactly(5);
    }

    @Test
    void refusesACallOneSecondLaterAndSaysToWaitTwoMore() {
        source.latest("cs.LG", 5);
        clock.advance(Duration.ofSeconds(1));

        RateLimitedException e = assertThrows(RateLimitedException.class, () -> source.latest("cs.LG", 5));

        assertThat(e.retryAfter()).isEqualTo(Duration.ofSeconds(2));
        assertThat(arxiv.callCount()).isEqualTo(1);
    }

    @Test
    void theWaitIsRoundedUpToWholeSeconds() {
        source.latest("cs.LG", 5);
        clock.advance(Duration.ofMillis(1500));

        RateLimitedException e = assertThrows(RateLimitedException.class, () -> source.latest("cs.LG", 5));

        assertThat(e.retryAfter()).isEqualTo(Duration.ofMillis(1500));
        assertThat(e.retryAfterSeconds()).isEqualTo(2);
    }

    @Test
    void allowsTheNextCallExactlyThreeSecondsLater() {
        source.latest("cs.LG", 5);
        clock.advance(THREE_SECONDS);

        source.latest("cs.LG", 5);

        assertThat(arxiv.callCount()).isEqualTo(2);
    }

    @Test
    void refusesACallJustBeforeThreeSeconds() {
        source.latest("cs.LG", 5);
        clock.advance(THREE_SECONDS.minusMillis(1));

        assertThatThrownBy(() -> source.latest("cs.LG", 5)).isInstanceOf(RateLimitedException.class);
    }

    @Test
    void theLimitAppliesAcrossCategories() {
        source.latest("cs.LG", 5);

        assertThatThrownBy(() -> source.latest("stat.ML", 5)).isInstanceOf(RateLimitedException.class);
    }

    @Test
    void aFailedCallStillStartsANewWindow() {
        UpstreamUnavailableException failure = new UpstreamUnavailableException("arXiv did not answer");
        arxiv.failingWith(failure);

        assertThatThrownBy(() -> source.latest("cs.LG", 5)).isSameAs(failure);
        clock.advance(Duration.ofSeconds(1));

        assertThatThrownBy(() -> source.latest("cs.LG", 5)).isInstanceOf(RateLimitedException.class);
        assertThat(arxiv.callCount()).isEqualTo(1);
    }

    @Test
    void aRefusedCallDoesNotMoveTheWindow() {
        source.latest("cs.LG", 5);
        clock.advance(Duration.ofSeconds(2));
        assertThatThrownBy(() -> source.latest("cs.LG", 5)).isInstanceOf(RateLimitedException.class);
        clock.advance(Duration.ofSeconds(1));

        source.latest("cs.LG", 5);

        assertThat(arxiv.callCount()).isEqualTo(2);
    }

    @Test
    void ofManySimultaneousRequestsOnlyOneReachesArxiv() throws Exception {
        int requests = 8;
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> outcomes = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                outcomes.add(pool.submit(() -> {
                    start.await();
                    try {
                        source.latest("cs.LG", 5);
                        return true;
                    } catch (RateLimitedException e) {
                        return false;
                    }
                }));
            }
            start.countDown();

            int passed = 0;
            for (Future<Boolean> outcome : outcomes) {
                if (outcome.get(10, TimeUnit.SECONDS)) {
                    passed++;
                }
            }
            assertThat(passed).isEqualTo(1);
            assertThat(arxiv.callCount()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rejectsInvalidSettings() {
        assertThatThrownBy(() -> new RateLimitedPaperSource(null, THREE_SECONDS, clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RateLimitedPaperSource(arxiv, null, clock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RateLimitedPaperSource(arxiv, THREE_SECONDS, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RateLimitedPaperSource(arxiv, Duration.ofSeconds(-1), clock))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
