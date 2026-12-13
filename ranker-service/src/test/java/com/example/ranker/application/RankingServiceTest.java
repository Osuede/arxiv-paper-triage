package com.example.ranker.application;

import static com.example.ranker.application.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;

import com.example.ranker.domain.InterestProfile;
import com.example.ranker.domain.InvalidProfileException;
import com.example.ranker.domain.InvalidQueryException;
import com.example.ranker.domain.KeywordScorer;
import com.example.ranker.domain.Paper;
import com.example.ranker.domain.PaperNotFoundException;
import com.example.ranker.domain.PaperRelevantEvent;
import com.example.ranker.domain.ProfileUpdatedEvent;
import com.example.ranker.domain.RankedPaper;
import com.example.ranker.domain.RelevanceScorer;
import com.example.ranker.domain.TestPapers;
import com.example.ranker.infrastructure.InMemoryPaperRepository;
import com.example.ranker.infrastructure.InMemoryProfileStore;

/**
 * Uses the real in-memory adapters (they are plain maps) and a scorer that returns the score
 * set for each paper id, so every test controls its scores exactly.
 */
class RankingServiceTest {

    private static final Instant NOON = Instant.parse("2026-12-10T12:00:00Z");

    private final Map<String, Double> scores = new HashMap<>();
    private final List<Paper> scoredPapers = new ArrayList<>();
    private final List<InterestProfile> usedProfiles = new ArrayList<>();
    private final List<List<Paper>> usedCorpora = new ArrayList<>();
    private final RelevanceScorer fixedScorer = (paper, profile, corpus) -> {
        scoredPapers.add(paper);
        usedProfiles.add(profile);
        usedCorpora.add(List.copyOf(corpus));
        return scores.getOrDefault(paper.paperId(), 0.0);
    };

    private final InMemoryPaperRepository papers = new InMemoryPaperRepository();
    private final InMemoryProfileStore profiles = new InMemoryProfileStore();
    private final List<Object> published = new ArrayList<>();
    private final ApplicationEventPublisher events = published::add;

    private final RankingService service = new RankingService(fixedScorer, papers, profiles, events, 0.5);

    // ---- score (UC-2, UC-5)

    @Test
    void storesANewPaperWithItsScore() {
        scores.put("2612.00001", 0.25);

        service.score(event("2612.00001", "Title", "Abstract"));

        assertThat(papers.findById("2612.00001")).map(RankedPaper::score).contains(0.25);
    }

    @Test
    void turnsEveryEventFieldIntoAPaperField() {
        PaperFetched event = new PaperFetched("7c9e6679-7425-40de-944b-e07fc1f90ae7", "2612.01234", "Title",
                "We study ...", List.of("A. Researcher", "B. Scientist"), "cs.CL", NOON,
                "http://arxiv.org/abs/2612.01234v1");

        service.score(event);

        assertThat(service.get("2612.01234").paper()).isEqualTo(new Paper("2612.01234", "Title", "We study ...",
                List.of("A. Researcher", "B. Scientist"), "cs.CL", NOON, "http://arxiv.org/abs/2612.01234v1"));
    }

    @Test
    void scoresWithTheCurrentProfileAndTheStoredPapersAsCorpus() {
        service.score(event("2612.00001", "First", "Abstract"));
        profiles.save(InterestProfile.of(Map.of("genomics", 3.0)));

        service.score(event("2612.00002", "Second", "Abstract"));

        assertThat(usedProfiles.get(1)).isEqualTo(InterestProfile.of(Map.of("genomics", 3.0)));
        assertThat(usedCorpora.get(1)).extracting(Paper::paperId).containsExactly("2612.00001");
    }

    @Test
    void announcesANewPaperThatReachesTheThreshold() {
        scores.put("2612.00001", 0.5);

        service.score(event("2612.00001", "Title", "Abstract"));

        assertThat(published).containsExactly(new PaperRelevantEvent(service.get("2612.00001")));
    }

    @Test
    void doesNotAnnounceAPaperBelowTheThreshold() {
        scores.put("2612.00001", 0.49);

        service.score(event("2612.00001", "Title", "Abstract"));

        assertThat(published).isEmpty();
        assertThat(papers.findAll()).hasSize(1);
    }

    @Test
    void ignoresAPaperThatIsAlreadyStored() {
        scores.put("2612.00001", 0.75);
        service.score(event("2612.00001", "First version", "Abstract"));
        RankedPaper stored = service.get("2612.00001");
        published.clear();

        service.score(event("2612.00001", "Second version", "Abstract"));

        assertThat(papers.findAll()).containsExactly(stored);
        assertThat(published).isEmpty();
    }

    // ---- rescoreAll (FR-9)

    @Test
    void rescoresEveryStoredPaperWithTheCurrentProfile() {
        service.score(event("2612.00001", "First", "Abstract"));
        service.score(event("2612.00002", "Second", "Abstract"));
        scores.put("2612.00001", 0.9);
        scores.put("2612.00002", 0.1);
        InterestProfile newProfile = InterestProfile.of(Map.of("genomics", 1.0));
        profiles.save(newProfile);
        usedProfiles.clear();
        usedCorpora.clear();

        service.rescoreAll();

        assertThat(service.get("2612.00001").score()).isEqualTo(0.9);
        assertThat(service.get("2612.00002").score()).isEqualTo(0.1);
        assertThat(usedProfiles).containsOnly(newProfile);
        assertThat(usedCorpora).allSatisfy(corpus ->
                assertThat(corpus).extracting(Paper::paperId).containsExactlyInAnyOrder("2612.00001", "2612.00002"));
    }

    @Test
    void rescoresAllStoredPapersWithOneScoreAllCall() {
        store("a", 0.0, "cs.LG", NOON);
        store("b", 0.0, "cs.LG", NOON);
        List<List<String>> scoreAllCorpora = new ArrayList<>();
        RelevanceScorer batchScorer = new RelevanceScorer() {
            @Override
            public double score(Paper paper, InterestProfile profile, Collection<Paper> corpus) {
                throw new AssertionError("rescoreAll must score through scoreAll");
            }

            @Override
            public Map<String, Double> scoreAll(Collection<Paper> all, InterestProfile profile) {
                scoreAllCorpora.add(all.stream().map(Paper::paperId).toList());
                return Map.of("a", 0.7, "b", 0.3);
            }
        };

        new RankingService(batchScorer, papers, profiles, events, 0.5).rescoreAll();

        assertThat(scoreAllCorpora).hasSize(1);
        assertThat(scoreAllCorpora.get(0)).containsExactlyInAnyOrder("a", "b");
        assertThat(service.get("a").score()).isEqualTo(0.7);
        assertThat(service.get("b").score()).isEqualTo(0.3);
    }

    @Test
    void rescoringNeverAnnouncesEvenAPaperThatNowReachesTheThreshold() {
        service.score(event("2612.00001", "Title", "Abstract"));
        scores.put("2612.00001", 1.0);

        service.rescoreAll();

        assertThat(service.get("2612.00001").score()).isEqualTo(1.0);
        assertThat(published).isEmpty();
    }

    // ---- list and get (UC-3)

    @Test
    void listsBestScoreFirstThenNewestThenById() {
        store("a", 0.5, "cs.LG", NOON);
        store("b", 0.9, "cs.LG", NOON);
        store("c", 0.5, "cs.LG", NOON.plusSeconds(60));
        store("d", 0.5, "cs.LG", NOON);

        assertThat(ids(service.list(null, 0.0, 20))).containsExactly("b", "c", "a", "d");
    }

    @Test
    void filtersByExactCategory() {
        store("a", 0.5, "cs.LG", NOON);
        store("b", 0.6, "cs.AI", NOON);

        assertThat(ids(service.list("cs.AI", 0.0, 20))).containsExactly("b");
        assertThat(ids(service.list("cs.ai", 0.0, 20))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void aBlankCategoryMeansEveryCategory(String category) {
        store("a", 0.5, "cs.LG", NOON);
        store("b", 0.6, "cs.AI", NOON);

        assertThat(ids(service.list(category, 0.0, 20))).containsExactly("b", "a");
    }

    @Test
    void aCategoryWithNoPapersGivesAnEmptyList() {
        store("a", 0.5, "cs.LG", NOON);

        assertThat(service.list("stat.ML", 0.0, 20)).isEmpty();
    }

    @Test
    void keepsPapersScoringExactlyTheMinimum() {
        store("a", 0.2, "cs.LG", NOON);
        store("b", 0.5, "cs.LG", NOON);
        store("c", 0.9, "cs.LG", NOON);

        assertThat(ids(service.list(null, 0.5, 20))).containsExactly("c", "b");
    }

    @Test
    void returnsAtMostLimitPapers() {
        store("a", 0.2, "cs.LG", NOON);
        store("b", 0.5, "cs.LG", NOON);
        store("c", 0.9, "cs.LG", NOON);

        assertThat(ids(service.list(null, 0.0, 2))).containsExactly("c", "b");
    }

    @Test
    void acceptsTheEndsOfEachRange() {
        store("a", 1.0, "cs.LG", NOON);

        assertThat(service.list(null, 1.0, 1)).hasSize(1);
        assertThat(service.list(null, 0.0, 100)).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, 2.0, Double.NaN})
    void rejectsAMinScoreOutsideZeroToOne(double minScore) {
        assertThatThrownBy(() -> service.list(null, minScore, 20))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessage("minScore must be from 0 to 1, but was " + minScore);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 101})
    void rejectsALimitOutsideOneToAHundred(int limit) {
        assertThatThrownBy(() -> service.list(null, 0.0, limit))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessage("limit must be from 1 to 100, but was " + limit);
    }

    @Test
    void getsOneStoredPaper() {
        store("a", 0.5, "cs.LG", NOON);

        assertThat(service.get("a").paper().paperId()).isEqualTo("a");
    }

    @Test
    void getFailsForAnUnknownId() {
        assertThatThrownBy(() -> service.get("nope"))
                .isInstanceOf(PaperNotFoundException.class)
                .hasMessage("No paper with id 'nope' is stored");
    }

    // ---- setProfile and getProfile (UC-4)

    @Test
    void startsWithTheEmptyProfile() {
        assertThat(service.getProfile()).isEqualTo(InterestProfile.empty());
    }

    @Test
    void setsANormalisedProfileAndReturnsIt() {
        Map<String, Double> keywords = new LinkedHashMap<>();
        keywords.put(" Genomics ", 3.0);
        keywords.put("Transformer", 1.0);

        InterestProfile profile = service.setProfile(keywords);

        assertThat(profile.keywords()).containsExactly(entry("genomics", 3.0), entry("transformer", 1.0));
        assertThat(service.getProfile()).isEqualTo(profile);
    }

    @Test
    void announcesTheChangeAfterTheNewProfileIsSaved() {
        List<InterestProfile> profileWhenAnnounced = new ArrayList<>();
        RankingService watched = new RankingService(fixedScorer, papers, profiles,
                event -> profileWhenAnnounced.add(profiles.get()), 0.5);

        InterestProfile profile = watched.setProfile(Map.of("genomics", 1.0));

        assertThat(profileWhenAnnounced).containsExactly(profile);
    }

    @Test
    void publishesProfileUpdatedEvent() {
        service.setProfile(Map.of("genomics", 1.0));

        assertThat(published).containsExactly(new ProfileUpdatedEvent());
    }

    @Test
    void anInvalidProfileChangesNothing() {
        InterestProfile old = service.setProfile(Map.of("genomics", 1.0));
        published.clear();

        assertThatThrownBy(() -> service.setProfile(Map.of("genomics", 0.0)))
                .isInstanceOf(InvalidProfileException.class);
        assertThatThrownBy(() -> service.setProfile(Map.of()))
                .isInstanceOf(InvalidProfileException.class);

        assertThat(service.getProfile()).isEqualTo(old);
        assertThat(published).isEmpty();
    }

    // ---- with the real keyword scorer (AC-8)

    @Test
    void scoresAc8PapersWithTheKeywordScorer() {
        RankingService keyword = new RankingService(new KeywordScorer(), papers, profiles, events, 0.5);
        Map<String, Double> keywords = new LinkedHashMap<>();
        keywords.put("genomics", 3.0);
        keywords.put("transformer", 1.0);
        profiles.save(InterestProfile.of(keywords));

        keyword.score(event("2612.00001", "Genomics of maize", "Yields."));
        keyword.score(event("2612.00002", "A transformer for genomics", "Yields."));
        keyword.score(event("2612.00003", "Protein folding", "Shapes."));

        assertThat(keyword.get("2612.00001").score()).isEqualTo(0.75);
        assertThat(keyword.get("2612.00002").score()).isEqualTo(1.0);
        assertThat(keyword.get("2612.00003").score()).isEqualTo(0.0);
    }

    // ---- constructor

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 1.1, Double.NaN})
    void rejectsAThresholdOutsideZeroToOne(double threshold) {
        assertThatThrownBy(() -> new RankingService(fixedScorer, papers, profiles, events, threshold))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("relevanceThreshold must be from 0 to 1, but was " + threshold);
    }

    @Test
    void rejectsMissingCollaborators() {
        assertThatThrownBy(() -> new RankingService(null, papers, profiles, events, 0.5))
                .isInstanceOf(NullPointerException.class).hasMessage("scorer");
        assertThatThrownBy(() -> new RankingService(fixedScorer, null, profiles, events, 0.5))
                .isInstanceOf(NullPointerException.class).hasMessage("papers");
        assertThatThrownBy(() -> new RankingService(fixedScorer, papers, null, events, 0.5))
                .isInstanceOf(NullPointerException.class).hasMessage("profiles");
        assertThatThrownBy(() -> new RankingService(fixedScorer, papers, profiles, null, 0.5))
                .isInstanceOf(NullPointerException.class).hasMessage("events");
    }

    private void store(String paperId, double score, String category, Instant publishedAt) {
        papers.saveIfAbsent(new RankedPaper(
                TestPapers.paper(paperId, "Title " + paperId, "Abstract", category, publishedAt), score));
    }

    private static List<String> ids(List<RankedPaper> ranked) {
        return ranked.stream().map(r -> r.paper().paperId()).toList();
    }
}
