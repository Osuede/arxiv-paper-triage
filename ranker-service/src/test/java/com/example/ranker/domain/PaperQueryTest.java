package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PaperQueryTest {

    private static final Instant NOON = Instant.parse("2026-12-10T12:00:00Z");

    private final List<RankedPaper> papers = new ArrayList<>();

    @Test
    void theDefaultsAndLimitsFollowTheSpec() {
        assertThat(PaperQuery.DEFAULT_MIN_SCORE).isEqualTo(0.0);
        assertThat(PaperQuery.DEFAULT_LIMIT).isEqualTo(20);
        assertThat(PaperQuery.MAX_LIMIT).isEqualTo(100);
    }

    // ---- select

    @Test
    void selectsBestScoreFirstThenNewestThenById() {
        add("a", 0.5, "cs.LG", NOON);
        add("b", 0.9, "cs.LG", NOON);
        add("c", 0.5, "cs.LG", NOON.plusSeconds(60));
        add("d", 0.5, "cs.LG", NOON);

        assertThat(select(null, 0.0, 20)).containsExactly("b", "c", "a", "d");
    }

    @Test
    void putsAPaperWithoutADateAfterTheDatedOnesWithTheSameScore() {
        add("a", 0.5, "cs.LG", null);
        add("b", 0.5, "cs.LG", NOON);

        assertThat(select(null, 0.0, 20)).containsExactly("b", "a");
    }

    @Test
    void filtersByExactCategory() {
        add("a", 0.5, "cs.LG", NOON);
        add("b", 0.6, "cs.AI", NOON);

        assertThat(select("cs.AI", 0.0, 20)).containsExactly("b");
        assertThat(select("cs.ai", 0.0, 20)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void aMissingOrBlankCategoryMeansEveryCategory(String category) {
        add("a", 0.5, "cs.LG", NOON);
        add("b", 0.6, "cs.AI", NOON);

        assertThat(select(category, 0.0, 20)).containsExactly("b", "a");
    }

    @Test
    void aCategoryWithNoPapersSelectsNothing() {
        add("a", 0.5, "cs.LG", NOON);

        assertThat(select("stat.ML", 0.0, 20)).isEmpty();
    }

    @Test
    void keepsPapersScoringExactlyTheMinimum() {
        add("a", 0.2, "cs.LG", NOON);
        add("b", 0.5, "cs.LG", NOON);
        add("c", 0.9, "cs.LG", NOON);

        assertThat(select(null, 0.5, 20)).containsExactly("c", "b");
    }

    @Test
    void selectsAtMostLimitPapers() {
        add("a", 0.2, "cs.LG", NOON);
        add("b", 0.5, "cs.LG", NOON);
        add("c", 0.9, "cs.LG", NOON);

        assertThat(select(null, 0.0, 2)).containsExactly("c", "b");
    }

    @Test
    void selectsNothingFromNoPapers() {
        assertThat(select(null, 0.0, 20)).isEmpty();
    }

    // ---- validation

    @Test
    void acceptsTheEndsOfEachRange() {
        assertThatCode(() -> new PaperQuery(null, 0.0, 1)).doesNotThrowAnyException();
        assertThatCode(() -> new PaperQuery(null, 1.0, 100)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, 2.0, Double.NaN})
    void rejectsAMinScoreOutsideZeroToOne(double minScore) {
        assertThatThrownBy(() -> new PaperQuery(null, minScore, 20))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessage("minScore must be from 0 to 1, but was " + minScore);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 101})
    void rejectsALimitOutsideOneToAHundred(int limit) {
        assertThatThrownBy(() -> new PaperQuery(null, 0.0, limit))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessage("limit must be from 1 to 100, but was " + limit);
    }

    @Test
    void reportsTheMinScoreFirstWhenBothFiltersAreOutOfRange() {
        assertThatThrownBy(() -> new PaperQuery(null, 2.0, 0))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessage("minScore must be from 0 to 1, but was 2.0");
    }

    private void add(String paperId, double score, String category, Instant publishedAt) {
        papers.add(new RankedPaper(
                TestPapers.paper(paperId, "Title " + paperId, "Abstract", category, publishedAt), score));
    }

    private List<String> select(String category, double minScore, int limit) {
        return new PaperQuery(category, minScore, limit).select(papers).stream()
                .map(ranked -> ranked.paper().paperId()).toList();
    }
}
