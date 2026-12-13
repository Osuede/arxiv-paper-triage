package com.example.ranker.domain;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Which stored papers a listing returns, and in which order (UC-3, spec section 7): the papers
 * of exactly {@code category} when one is given, scoring at least {@code minScore}, best first,
 * at most {@code limit} of them.
 *
 * <p>A query is checked when it is made, so an out-of-range filter never reaches the papers. A
 * null or blank category means every category.
 */
public record PaperQuery(String category, double minScore, int limit) {

    public static final double DEFAULT_MIN_SCORE = 0.0;
    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    /** Best score first; among equal scores the newest paper first; then by id so the order is stable. */
    private static final Comparator<RankedPaper> BEST_FIRST = Comparator
            .comparingDouble(RankedPaper::score).reversed()
            .thenComparing((RankedPaper ranked) -> ranked.paper().publishedAt(),
                    Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing((RankedPaper ranked) -> ranked.paper().paperId());

    public PaperQuery {
        if (!(minScore >= 0.0 && minScore <= 1.0)) {
            throw new InvalidQueryException("minScore must be from 0 to 1, but was " + minScore);
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new InvalidQueryException("limit must be from 1 to " + MAX_LIMIT + ", but was " + limit);
        }
    }

    /** The papers of {@code papers} that this query returns, best first. */
    public List<RankedPaper> select(Collection<RankedPaper> papers) {
        boolean anyCategory = category == null || category.isBlank();
        return papers.stream()
                .filter(ranked -> anyCategory || category.equals(ranked.paper().category()))
                .filter(ranked -> ranked.score() >= minScore)
                .sorted(BEST_FIRST)
                .limit(limit)
                .toList();
    }
}
