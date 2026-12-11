package com.example.ranker.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.ranker.domain.TestPapers;

/** Builds {@link PaperFetched} events for tests, each with a new eventId as the collector does. */
public final class TestEvents {

    private TestEvents() {
    }

    public static PaperFetched event(String paperId, String title, String summary) {
        return event(paperId, title, summary, "cs.LG", TestPapers.PUBLISHED_AT);
    }

    public static PaperFetched event(String paperId, String title, String summary, String category,
            Instant publishedAt) {
        return new PaperFetched(UUID.randomUUID().toString(), paperId, title, summary, List.of("A. Researcher"),
                category, publishedAt, "http://arxiv.org/abs/" + paperId + "v1");
    }
}
