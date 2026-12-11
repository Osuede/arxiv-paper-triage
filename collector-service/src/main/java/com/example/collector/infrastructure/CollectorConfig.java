package com.example.collector.infrastructure;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;

import com.example.collector.application.CollectService;
import com.example.collector.application.PaperPublisher;
import com.example.collector.domain.CategoryCatalog;
import com.example.collector.domain.EmptyAbstractFilter;
import com.example.collector.domain.PaperFilter;
import com.example.collector.domain.PaperSource;
import com.example.collector.domain.WithdrawnFilter;

/**
 * Spring wiring for the collector, in one place: the arXiv adapter inside the rate-limiting
 * decorator, the filter chain in spec order, the Kafka publisher, and the CollectService facade.
 * The classes it wires do not know about Spring.
 */
@Configuration
public class CollectorConfig {

    /** The rate limiter's clock; tests replace it with one they can move. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public CategoryCatalog categoryCatalog() {
        return new CategoryCatalog();
    }

    /** Decorator: RateLimitedPaperSource wraps ArxivPaperSource, which stays unaware of the limit. */
    @Bean
    public PaperSource paperSource(@Value("${collector.arxiv.base-url}") String baseUrl,
                                   @Value("${collector.arxiv.timeout}") Duration timeout,
                                   @Value("${collector.arxiv.min-interval}") Duration minInterval,
                                   Clock clock) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        return new RateLimitedPaperSource(new ArxivPaperSource(http, baseUrl, timeout), minInterval, clock);
    }

    /** Chain of Responsibility, in spec order (section 5): empty abstract first, then withdrawn. */
    @Bean
    public PaperFilter paperFilter() {
        PaperFilter chain = new EmptyAbstractFilter();
        chain.setNext(new WithdrawnFilter());
        return chain;
    }

    @Bean
    public PaperPublisher paperPublisher(KafkaTemplate<String, String> kafkaTemplate,
                                         @Value("${collector.kafka.publish-timeout}") Duration timeout) {
        return new KafkaPaperPublisher(kafkaTemplate, KafkaTopicConfig.PAPERS_FETCHED, timeout);
    }

    @Bean
    public CollectService collectService(CategoryCatalog catalog, PaperSource source, PaperFilter filter,
                                         PaperPublisher publisher) {
        return new CollectService(catalog, source, filter, publisher);
    }
}
