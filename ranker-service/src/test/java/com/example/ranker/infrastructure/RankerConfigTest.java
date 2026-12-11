package com.example.ranker.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.example.ranker.application.RankingService;
import com.example.ranker.application.TestEvents;
import com.example.ranker.domain.KeywordScorer;
import com.example.ranker.domain.PaperRelevantEvent;
import com.example.ranker.domain.TfIdfScorer;

/** Calls the bean methods directly, without Spring, to check how the ranker is put together. */
class RankerConfigTest {

    private final RankerConfig config = new RankerConfig();

    @Test
    void theSettingChoosesTheScorer() {
        assertThat(config.relevanceScorer(config.scorerFactory(), "keyword")).isInstanceOf(KeywordScorer.class);
        assertThat(config.relevanceScorer(config.scorerFactory(), "tfidf")).isInstanceOf(TfIdfScorer.class);
    }

    @Test
    void anUnknownScorerNameFails() {
        assertThatThrownBy(() -> config.relevanceScorer(config.scorerFactory(), "bm25"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown scorer 'bm25': use keyword or tfidf");
    }

    @Test
    void theStoresAreInMemory() {
        assertThat(config.paperRepository()).isInstanceOf(InMemoryPaperRepository.class);
        assertThat(config.profileStore()).isInstanceOf(InMemoryProfileStore.class);
    }

    @Test
    void theRankingServiceUsesTheThresholdItIsGiven() {
        List<Object> published = new ArrayList<>();
        RankingService service = config.rankingService(new KeywordScorer(), config.paperRepository(),
                config.profileStore(), published::add, 0.8);
        service.setProfile(Map.of("genomics", 3.0, "transformer", 1.0));
        published.clear();

        service.score(TestEvents.event("2612.00001", "Genomics", "Abstract"));     // 0.75: below 0.8
        service.score(TestEvents.event("2612.00002", "Genomics transformer", "")); // 1.0

        assertThat(published).singleElement().isInstanceOfSatisfying(PaperRelevantEvent.class,
                e -> assertThat(e.paper().paper().paperId()).isEqualTo("2612.00002"));
    }

    @Test
    void buildsTheConsumerAndTheObservers() {
        RankingService service = config.rankingService(new KeywordScorer(), config.paperRepository(),
                config.profileStore(), event -> { }, 0.5);

        assertThat(config.paperConsumer(service)).isNotNull();
        assertThat(config.rescoreListener(service)).isNotNull();
        assertThat(config.relevantPaperNotifier()).isNotNull();
    }
}
