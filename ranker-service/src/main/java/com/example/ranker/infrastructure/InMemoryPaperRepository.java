package com.example.ranker.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import com.example.ranker.domain.PaperRepository;
import com.example.ranker.domain.RankedPaper;

/**
 * Pattern: Repository (the adapter for the {@link PaperRepository} port). Keeps the papers in
 * a map keyed by paperId, so they are lost when the ranker stops (spec section 11).
 *
 * <p>{@code saveIfAbsent} is one atomic step, which makes a redelivered event harmless
 * (idempotent consumer, AC-9).
 */
public class InMemoryPaperRepository implements PaperRepository {

    private final ConcurrentMap<String, RankedPaper> papers = new ConcurrentHashMap<>();

    @Override
    public boolean saveIfAbsent(RankedPaper paper) {
        return papers.putIfAbsent(paper.paper().paperId(), paper) == null;
    }

    @Override
    public void update(RankedPaper paper) {
        papers.replace(paper.paper().paperId(), paper);
    }

    @Override
    public List<RankedPaper> findAll() {
        return List.copyOf(papers.values());
    }

    @Override
    public Optional<RankedPaper> findById(String paperId) {
        return Optional.ofNullable(papers.get(paperId));
    }
}
