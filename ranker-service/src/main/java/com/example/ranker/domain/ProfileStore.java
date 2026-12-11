package com.example.ranker.domain;

/** Pattern: Port. Holds the one interest profile. It starts as {@link InterestProfile#empty()}. */
public interface ProfileStore {

    InterestProfile get();

    void save(InterestProfile profile);
}
