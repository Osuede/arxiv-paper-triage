package com.example.ranker.infrastructure;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.ranker.application.PaperConsumer;
import com.example.ranker.application.RankingService;
import com.example.ranker.application.RescoreListener;
import com.example.ranker.domain.PaperRepository;
import com.example.ranker.domain.ProfileStore;
import com.example.ranker.domain.RelevanceScorer;
import com.example.ranker.domain.ScorerFactory;

/**
 * Spring wiring for the ranker, in one place: the scorer chosen by {@code ranker.scorer}, the
 * in-memory adapters, the RankingService facade, the Kafka consumer and the two observers. The
 * classes it wires, apart from the listener annotations, do not know about Spring.
 */
@Configuration
public class RankerConfig {

    @Bean
    public ScorerFactory scorerFactory() {
        return new ScorerFactory();
    }

    /** Factory: the setting names the Strategy; an unknown name stops the ranker at startup. */
    @Bean
    public RelevanceScorer relevanceScorer(ScorerFactory scorerFactory, @Value("${ranker.scorer}") String name) {
        return scorerFactory.forName(name);
    }

    @Bean
    public PaperRepository paperRepository() {
        return new InMemoryPaperRepository();
    }

    @Bean
    public ProfileStore profileStore() {
        return new InMemoryProfileStore();
    }

    @Bean
    public RankingService rankingService(RelevanceScorer scorer, PaperRepository papers, ProfileStore profiles,
                                         ApplicationEventPublisher events,
                                         @Value("${ranker.relevance-threshold}") double relevanceThreshold) {
        return new RankingService(scorer, papers, profiles, events, relevanceThreshold);
    }

    @Bean
    public PaperConsumer paperConsumer(RankingService rankingService) {
        return new PaperConsumer(rankingService);
    }

    @Bean
    public RescoreListener rescoreListener(RankingService rankingService) {
        return new RescoreListener(rankingService);
    }

    @Bean
    public RelevantPaperNotifier relevantPaperNotifier() {
        return new RelevantPaperNotifier();
    }
}
