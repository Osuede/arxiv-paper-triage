package com.example.ranker.domain;

import java.util.Collection;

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
}
