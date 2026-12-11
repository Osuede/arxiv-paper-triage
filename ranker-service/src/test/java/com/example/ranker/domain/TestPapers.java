package com.example.ranker.domain;

import java.time.Instant;
import java.util.List;

/** Builds papers for tests, so each test shows only the fields it cares about. */
public final class TestPapers {

    public static final Instant PUBLISHED_AT = Instant.parse("2026-12-10T18:00:00Z");

    private TestPapers() {
    }

    public static Paper paper(String paperId, String title, String summary) {
        return paper(paperId, title, summary, "cs.LG", PUBLISHED_AT);
    }

    public static Paper paper(String paperId, String title, String summary, String category, Instant publishedAt) {
        return new Paper(paperId, title, summary, List.of("A. Researcher"), category, publishedAt,
                "http://arxiv.org/abs/" + paperId + "v1");
    }

    public static Paper withId(String paperId) {
        return paper(paperId, "Title of " + paperId, "Abstract of " + paperId);
    }
}
