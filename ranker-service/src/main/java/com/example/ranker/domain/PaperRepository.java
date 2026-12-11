package com.example.ranker.domain;

import java.util.List;
import java.util.Optional;

/**
 * Pattern: Repository (a port). Stores ranked papers, one per {@code paperId}. The domain
 * does not know how they are stored.
 */
public interface PaperRepository {

    /**
     * Stores the paper unless a paper with its id is already stored.
     *
     * @return true if it was stored, false if its id was already there (nothing changes)
     */
    boolean saveIfAbsent(RankedPaper paper);

    /** Replaces the stored paper that has the same id. Does nothing if there is none. */
    void update(RankedPaper paper);

    List<RankedPaper> findAll();

    Optional<RankedPaper> findById(String paperId);
}
