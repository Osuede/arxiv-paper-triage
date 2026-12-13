package com.example.ranker.domain;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pattern: Strategy. One way of scoring a paper against the interest profile. A new way to
 * score is a new class; {@code RankingService} does not change.
 */
public interface RelevanceScorer {

    /**
     * Scores {@code paper} from 0 (unrelated) to 1 (matches everything the profile asks for).
     *
     * @param corpus the stored papers, which a scorer may use to weigh words; it may already
     *               contain {@code paper}
     */
    double score(Paper paper, InterestProfile profile, Collection<Paper> corpus);

    /**
     * Scores every paper of {@code papers}, with {@code papers} as the corpus, and returns the
     * scores by paper id in the order of {@code papers}. Each score is exactly what
     * {@link #score} gives for that paper. A scorer that can share work between the papers
     * overrides this.
     *
     * @param papers papers with distinct ids
     */
    default Map<String, Double> scoreAll(Collection<Paper> papers, InterestProfile profile) {
        Map<String, Double> scores = new LinkedHashMap<>();
        for (Paper paper : papers) {
            scores.put(paper.paperId(), score(paper, profile, papers));
        }
        return scores;
    }
}
