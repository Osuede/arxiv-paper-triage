package com.example.ranker.domain;

import java.util.Objects;

/** A paper with its relevance score, from 0 (unrelated) to 1 (matches the whole profile). */
public record RankedPaper(Paper paper, double score) {

    public RankedPaper {
        Objects.requireNonNull(paper, "paper");
        if (!(score >= 0.0 && score <= 1.0)) {
            throw new IllegalArgumentException("score must be from 0 to 1, but was " + score);
        }
    }
}
