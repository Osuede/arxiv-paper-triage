package com.example.ranker.application;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

import com.example.ranker.domain.InterestProfile;
import com.example.ranker.domain.InvalidQueryException;
import com.example.ranker.domain.Paper;
import com.example.ranker.domain.PaperNotFoundException;
import com.example.ranker.domain.PaperQuery;
import com.example.ranker.domain.PaperRelevantEvent;
import com.example.ranker.domain.PaperRepository;
import com.example.ranker.domain.ProfileStore;
import com.example.ranker.domain.ProfileUpdatedEvent;
import com.example.ranker.domain.RankedPaper;
import com.example.ranker.domain.RelevanceScorer;

/**
 * Pattern: Facade. One method per ranker use case (UC-2 to UC-5), so the controllers and the
 * Kafka consumer stay thin.
 *
 * <p>Scoring, re-scoring and setting the profile are synchronized: a paper that arrives while
 * the profile changes is scored either before the change (and then re-scored) or after it, never
 * with the old profile after the re-score.
 */
public class RankingService {

    private static final Logger log = LoggerFactory.getLogger(RankingService.class);

    private final RelevanceScorer scorer;
    private final PaperRepository papers;
    private final ProfileStore profiles;
    private final ApplicationEventPublisher events;
    private final double relevanceThreshold;

    public RankingService(RelevanceScorer scorer, PaperRepository papers, ProfileStore profiles,
            ApplicationEventPublisher events, double relevanceThreshold) {
        this.scorer = Objects.requireNonNull(scorer, "scorer");
        this.papers = Objects.requireNonNull(papers, "papers");
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.events = Objects.requireNonNull(events, "events");
        if (!(relevanceThreshold >= 0.0 && relevanceThreshold <= 1.0)) {
            throw new IllegalArgumentException("relevanceThreshold must be from 0 to 1, but was " + relevanceThreshold);
        }
        this.relevanceThreshold = relevanceThreshold;
    }

    /**
     * UC-2: scores the paper and stores it unless its id is already stored (idempotent: a
     * redelivered event changes nothing). A newly stored paper that reaches the threshold is
     * announced (UC-5).
     */
    public synchronized void score(PaperFetched event) {
        Paper paper = new Paper(event.paperId(), event.title(), event.summary(), event.authors(),
                event.category(), event.publishedAt(), event.link());
        RankedPaper ranked = new RankedPaper(paper, scorer.score(paper, profiles.get(), corpus()));
        if (!papers.saveIfAbsent(ranked)) {
            log.info("Paper {} is already stored; event {} changes nothing", paper.paperId(), event.eventId());
            return;
        }
        log.info("Stored paper {} with score {}", paper.paperId(), ranked.score());
        if (ranked.score() >= relevanceThreshold) {
            events.publishEvent(new PaperRelevantEvent(ranked));
        }
    }

    /**
     * FR-9: re-scores every stored paper with the current profile, in one call to the scorer so
     * it can share work between the papers. Never announces.
     */
    public synchronized void rescoreAll() {
        InterestProfile profile = profiles.get();
        List<RankedPaper> stored = papers.findAll();
        List<Paper> corpus = stored.stream().map(RankedPaper::paper).toList();
        Map<String, Double> scores = scorer.scoreAll(corpus, profile);
        for (RankedPaper ranked : stored) {
            papers.update(new RankedPaper(ranked.paper(), scores.get(ranked.paper().paperId())));
        }
        log.info("Re-scored {} papers", stored.size());
    }

    /**
     * UC-3: the stored papers that {@link PaperQuery} selects for these filters, best first.
     *
     * @throws InvalidQueryException when a filter is out of range
     */
    public List<RankedPaper> list(String category, double minScore, int limit) {
        return new PaperQuery(category, minScore, limit).select(papers.findAll());
    }

    /** UC-3: one stored paper. */
    public RankedPaper get(String paperId) {
        return papers.findById(paperId).orElseThrow(() -> new PaperNotFoundException(paperId));
    }

    /**
     * UC-4: validates and replaces the profile, then announces the change. The re-score runs
     * synchronously in a listener, so it is done when this method returns. An invalid profile
     * changes nothing.
     */
    public synchronized InterestProfile setProfile(Map<String, Double> keywords) {
        InterestProfile profile = InterestProfile.of(keywords);
        profiles.save(profile);
        events.publishEvent(new ProfileUpdatedEvent());
        return profile;
    }

    public InterestProfile getProfile() {
        return profiles.get();
    }

    private List<Paper> corpus() {
        return papers.findAll().stream().map(RankedPaper::paper).toList();
    }
}
