package com.example.ranker.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.example.ranker.domain.InterestProfile;

class InMemoryProfileStoreTest {

    private final InMemoryProfileStore store = new InMemoryProfileStore();

    @Test
    void startsWithTheEmptyProfile() {
        assertThat(store.get()).isEqualTo(InterestProfile.empty());
    }

    @Test
    void returnsTheLastSavedProfile() {
        InterestProfile first = InterestProfile.of(Map.of("genomics", 3.0));
        InterestProfile second = InterestProfile.of(Map.of("transformer", 1.0));

        store.save(first);
        store.save(second);

        assertThat(store.get()).isEqualTo(second);
    }

    @Test
    void rejectsAMissingProfile() {
        assertThatThrownBy(() -> store.save(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("profile");
    }
}
