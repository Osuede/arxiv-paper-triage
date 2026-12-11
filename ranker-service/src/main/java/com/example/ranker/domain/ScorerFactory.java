package com.example.ranker.domain;

/**
 * Pattern: Factory. Chooses the {@link RelevanceScorer} named by the {@code ranker.scorer}
 * setting, in one place.
 */
public class ScorerFactory {

    public static final String KEYWORD = "keyword";
    public static final String TFIDF = "tfidf";

    public RelevanceScorer forName(String name) {
        if (KEYWORD.equals(name)) {
            return new KeywordScorer();
        }
        if (TFIDF.equals(name)) {
            return new TfIdfScorer();
        }
        throw new IllegalArgumentException("Unknown scorer '" + name + "': use " + KEYWORD + " or " + TFIDF);
    }
}
