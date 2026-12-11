package com.example.ranker.application;

import java.time.Instant;
import java.util.List;

/**
 * The Kafka event read from {@code papers.fetched} (spec section 6).
 *
 * <p>The collector declares its own copy of this record; the two services share no code. The
 * JSON field names are the record component names. An event without the fields the ranker
 * needs (paperId, title, category, publishedAt) cannot be made, so reading it fails and the
 * message goes to the dead-letter topic (AC-16).
 */
public record PaperFetched(
        String eventId,
        String paperId,
        String title,
        String summary,
        List<String> authors,
        String category,
        Instant publishedAt,
        String link) {

    public PaperFetched {
        if (paperId == null || paperId.isBlank()) {
            throw new IllegalArgumentException("An event needs a paperId");
        }
        if (title == null || category == null || publishedAt == null) {
            throw new IllegalArgumentException("Event " + paperId + " needs a title, a category and publishedAt");
        }
        authors = authors == null ? List.of() : List.copyOf(authors);
    }
}
