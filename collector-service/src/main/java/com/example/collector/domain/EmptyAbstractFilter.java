package com.example.collector.domain;

/**
 * Chain of Responsibility (one link): rejects a paper whose abstract is missing or blank
 * (spec section 5, filter 1).
 */
public class EmptyAbstractFilter extends PaperFilter {

    @Override
    protected boolean passes(Paper paper) {
        return paper.summary() != null && !paper.summary().isBlank();
    }
}
