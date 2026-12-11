package com.example.collector.domain;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test double for the PaperSource port. It returns the papers it was given (at most
 * {@code max}) and remembers every call, so tests can check that arXiv was not called.
 * Tests use it instead of the real arXiv.
 */
public class FakePaperSource implements PaperSource {

    private final List<Paper> papers = new CopyOnWriteArrayList<>();
    private final List<String> requestedCategories = new CopyOnWriteArrayList<>();
    private final List<Integer> requestedMaxes = new CopyOnWriteArrayList<>();
    private volatile RuntimeException failure;

    /** The papers every later call returns. */
    public FakePaperSource returning(Paper... papers) {
        this.papers.clear();
        this.papers.addAll(List.of(papers));
        return this;
    }

    /** Every later call throws this failure (after being counted). */
    public FakePaperSource failingWith(RuntimeException failure) {
        this.failure = failure;
        return this;
    }

    /** Forgets the papers, the failure and the recorded calls, so a shared fake starts clean. */
    public FakePaperSource reset() {
        papers.clear();
        requestedCategories.clear();
        requestedMaxes.clear();
        failure = null;
        return this;
    }

    public int callCount() {
        return requestedCategories.size();
    }

    public List<String> requestedCategories() {
        return List.copyOf(requestedCategories);
    }

    public List<Integer> requestedMaxes() {
        return List.copyOf(requestedMaxes);
    }

    @Override
    public List<Paper> latest(String category, int max) {
        requestedCategories.add(category);
        requestedMaxes.add(max);
        if (failure != null) {
            throw failure;
        }
        return papers.stream().limit(max).toList();
    }
}
