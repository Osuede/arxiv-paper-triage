package com.example.ranker.infrastructure;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

import com.example.ranker.domain.InterestProfile;
import com.example.ranker.domain.ProfileStore;

/**
 * Pattern: Adapter for the {@link ProfileStore} port. Holds the one profile in memory; it
 * starts empty and is empty again after a restart (spec section 11).
 */
public class InMemoryProfileStore implements ProfileStore {

    private final AtomicReference<InterestProfile> profile = new AtomicReference<>(InterestProfile.empty());

    @Override
    public InterestProfile get() {
        return profile.get();
    }

    @Override
    public void save(InterestProfile newProfile) {
        profile.set(Objects.requireNonNull(newProfile, "profile"));
    }
}
