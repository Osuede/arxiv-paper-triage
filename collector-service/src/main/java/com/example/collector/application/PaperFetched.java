package com.example.collector.application;

import java.time.Instant;
import java.util.List;

/**
 * The Kafka event published to {@code papers.fetched} for each accepted paper (spec section 6).
 *
 * <p>The ranker declares its own copy of this record; the two services share no code. The
 * JSON field names are the record component names, so renaming one breaks the contract.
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
        authors = authors == null ? List.of() : List.copyOf(authors);
    }
}
