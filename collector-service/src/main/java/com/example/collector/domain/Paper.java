package com.example.collector.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * One arXiv paper as the collector sees it.
 *
 * <p>{@code paperId} is the arXiv id without its version and {@code category} is the
 * category that was fetched (spec section 5). The author list is copied, so the paper
 * cannot change after it is made.
 */
public record Paper(
        String paperId,
        String title,
        String summary,
        List<String> authors,
        String category,
        Instant publishedAt,
        String link) {

    public Paper {
        Objects.requireNonNull(paperId, "paperId");
        if (paperId.isBlank()) {
            throw new IllegalArgumentException("paperId must not be blank");
        }
        authors = authors == null ? List.of() : List.copyOf(authors);
    }
}
