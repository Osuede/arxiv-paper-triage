package com.example.collector.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Chain of Responsibility (one link): rejects a paper whose abstract says it
 * "has been withdrawn" (spec section 5, filter 2).
 *
 * <p>Case is ignored, and any run of spaces or line breaks counts as one space, because
 * arXiv wraps abstracts over several lines. A missing abstract is not this filter's
 * concern: it passes here and EmptyAbstractFilter rejects it.
 */
public class WithdrawnFilter extends PaperFilter {

    private static final String WITHDRAWN = "has been withdrawn";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    @Override
    protected boolean passes(Paper paper) {
        if (paper.summary() == null) {
            return true;
        }
        String normalized = WHITESPACE.matcher(paper.summary()).replaceAll(" ").toLowerCase(Locale.ROOT);
        return !normalized.contains(WITHDRAWN);
    }
}
