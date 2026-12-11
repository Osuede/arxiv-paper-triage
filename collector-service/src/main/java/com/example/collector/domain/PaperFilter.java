package com.example.collector.domain;

import java.util.Objects;

/**
 * Chain of Responsibility: each filter checks one rule and hands the paper on to the
 * next filter in the chain. The order is set in one place (CollectorConfig).
 *
 * <p>Template Method: {@link #accepts(Paper)} fixes the steps (own rule first, then the
 * next filter) and calls {@link #passes(Paper)}, the only step a subclass writes.
 */
public abstract class PaperFilter {

    private PaperFilter next;

    /** Links the next filter and returns it, so a chain reads {@code a.setNext(b).setNext(c)}. */
    public PaperFilter setNext(PaperFilter next) {
        this.next = Objects.requireNonNull(next, "next");
        return next;
    }

    /** True if this filter and every filter after it accept the paper. */
    public final boolean accepts(Paper paper) {
        Objects.requireNonNull(paper, "paper");
        if (!passes(paper)) {
            return false;
        }
        return next == null || next.accepts(paper);
    }

    /** This filter's own rule. */
    protected abstract boolean passes(Paper paper);
}
