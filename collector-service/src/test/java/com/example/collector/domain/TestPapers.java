package com.example.collector.domain;

import java.time.Instant;
import java.util.List;

/** Ready-made papers for tests. */
public final class TestPapers {

    public static final Instant PUBLISHED_AT = Instant.parse("2026-12-10T18:00:00Z");

    private TestPapers() {
    }

    /** A valid cs.LG paper with the given id. */
    public static Paper withId(String paperId) {
        return new Paper(paperId, "Predicting trait stability from genomic markers", "We study ...",
                List.of("A. Researcher", "B. Scientist"), "cs.LG", PUBLISHED_AT,
                "http://arxiv.org/abs/" + paperId + "v1");
    }

    /** A cs.LG paper with the given abstract, which may be null or blank. */
    public static Paper withSummary(String summary) {
        return new Paper("2612.01234", "Predicting trait stability from genomic markers", summary,
                List.of("A. Researcher"), "cs.LG", PUBLISHED_AT, "http://arxiv.org/abs/2612.01234v1");
    }
}
