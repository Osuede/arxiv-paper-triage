package com.example.ranker.application;

import java.util.Objects;

import org.springframework.kafka.annotation.KafkaListener;

/**
 * Reads {@code papers.fetched} (publish-subscribe: the collector does not know this class
 * exists) and hands each event to {@link RankingService}. The consumer group and the
 * dead-letter handling are set in {@code KafkaConsumerConfig} and {@code application.yml}.
 */
public class PaperConsumer {

    private final RankingService rankingService;

    public PaperConsumer(RankingService rankingService) {
        this.rankingService = Objects.requireNonNull(rankingService, "rankingService");
    }

    @KafkaListener(topics = "${ranker.kafka.topic}")
    public void on(PaperFetched event) {
        rankingService.score(event);
    }
}
