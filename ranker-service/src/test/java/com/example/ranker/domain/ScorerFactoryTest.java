package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ScorerFactoryTest {

    private final ScorerFactory factory = new ScorerFactory();

    @Test
    void keywordGivesTheKeywordScorer() {
        assertThat(factory.forName("keyword")).isInstanceOf(KeywordScorer.class);
    }

    @Test
    void tfidfGivesTheTfIdfScorer() {
        assertThat(factory.forName("tfidf")).isInstanceOf(TfIdfScorer.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"bm25", "Keyword", " tfidf"})
    void rejectsAnyOtherName(String name) {
        assertThatThrownBy(() -> factory.forName(name))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown scorer '" + name + "': use keyword or tfidf");
    }
}
