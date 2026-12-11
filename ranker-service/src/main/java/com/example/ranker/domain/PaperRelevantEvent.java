package com.example.ranker.domain;

import java.util.Objects;

/**
 * Pattern: Observer (the event). Says that a newly stored paper reached the relevance
 * threshold (UC-5). Re-scoring never sends it.
 */
public record PaperRelevantEvent(RankedPaper paper) {

    public PaperRelevantEvent {
        Objects.requireNonNull(paper, "paper");
    }
}
