package com.example.ranker.domain;

import static com.example.ranker.domain.TestPapers.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** The default {@code scoreAll}, through a scorer that only implements {@code score}. */
class RelevanceScorerTest {

    private final InterestProfile profile = InterestProfile.of(Map.of("genomics", 1.0));
    private final List<InterestProfile> usedProfiles = new ArrayList<>();
    private final List<Collection<Paper>> usedCorpora = new ArrayList<>();
    private final RelevanceScorer scorer = (paper, profile, corpus) -> {
        usedProfiles.add(profile);
        usedCorpora.add(corpus);
        return paper.paperId().equals("a") ? 0.5 : 0.25;
    };

    @Test
    void scoreAllScoresEveryPaperByIdInTheOrderOfThePapers() {
        List<Paper> papers = List.of(withId("b"), withId("a"), withId("c"));

        Map<String, Double> scores = scorer.scoreAll(papers, profile);

        assertThat(scores).containsExactly(entry("b", 0.25), entry("a", 0.5), entry("c", 0.25));
    }

    @Test
    void scoreAllUsesTheProfileAndAllThePapersAsTheCorpusForEachPaper() {
        List<Paper> papers = List.of(withId("a"), withId("b"));

        scorer.scoreAll(papers, profile);

        assertThat(usedProfiles).containsExactly(profile, profile);
        assertThat(usedCorpora).containsExactly(papers, papers);
    }

    @Test
    void scoreAllOfNoPapersIsEmpty() {
        assertThat(scorer.scoreAll(List.of(), profile)).isEmpty();
        assertThat(usedProfiles).isEmpty();
    }
}
