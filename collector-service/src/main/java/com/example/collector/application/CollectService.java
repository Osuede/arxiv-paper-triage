package com.example.collector.application;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.example.collector.domain.CategoryCatalog;
import com.example.collector.domain.InvalidMaxException;
import com.example.collector.domain.Paper;
import com.example.collector.domain.PaperFilter;
import com.example.collector.domain.PaperSource;

/**
 * Facade: UC-1 "Fetch papers for a category" behind one method, so the controller stays thin.
 *
 * <p>Order of checks (spec UC-1): the category first, then {@code max}, then the paper source
 * (which applies the rate limit), the filter chain, and publishing.
 */
public class CollectService {

    public static final int DEFAULT_MAX = 20;
    public static final int LOWEST_MAX = 1;
    public static final int HIGHEST_MAX = 50;

    private static final Logger log = LoggerFactory.getLogger(CollectService.class);

    private final CategoryCatalog catalog;
    private final PaperSource source;
    private final PaperFilter filter;
    private final PaperPublisher publisher;

    public CollectService(CategoryCatalog catalog, PaperSource source, PaperFilter filter, PaperPublisher publisher) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.source = Objects.requireNonNull(source, "source");
        this.filter = Objects.requireNonNull(filter, "filter");
        this.publisher = Objects.requireNonNull(publisher, "publisher");
    }

    /**
     * Fetches the newest papers of a category, drops the ones not worth ranking, and publishes
     * one event per remaining paper.
     *
     * @throws com.example.collector.domain.CategoryNotFoundException if the category is not supported
     * @throws InvalidMaxException if {@code max} is not from 1 to 50
     * @throws com.example.collector.domain.RateLimitedException if arXiv was called too recently
     * @throws com.example.collector.domain.UpstreamUnavailableException if arXiv fails
     * @throws com.example.collector.domain.PublishFailedException if Kafka does not acknowledge an event
     */
    public CollectAccepted collect(String category, int max) {
        catalog.require(category);
        if (max < LOWEST_MAX || max > HIGHEST_MAX) {
            throw new InvalidMaxException(
                    "max must be from " + LOWEST_MAX + " to " + HIGHEST_MAX + ", but was " + max);
        }

        String fetchId = UUID.randomUUID().toString();
        List<Paper> accepted = source.latest(category, max).stream()
                .filter(filter::accepts)
                .toList();
        for (Paper paper : accepted) {
            publisher.publish(toEvent(paper));
        }

        log.info("Fetch {}: published {} papers of {}", fetchId, accepted.size(), category);
        return new CollectAccepted(fetchId, category, accepted.size());
    }

    private static PaperFetched toEvent(Paper paper) {
        return new PaperFetched(UUID.randomUUID().toString(), paper.paperId(), paper.title(), paper.summary(),
                paper.authors(), paper.category(), paper.publishedAt(), paper.link());
    }
}
