package com.example.ranker.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.example.ranker.domain.RankedPaper;
import com.example.ranker.domain.TestPapers;

class InMemoryPaperRepositoryTest {

    private final InMemoryPaperRepository repository = new InMemoryPaperRepository();

    private final RankedPaper first = new RankedPaper(TestPapers.withId("2612.00001"), 0.5);
    private final RankedPaper second = new RankedPaper(TestPapers.withId("2612.00002"), 0.25);

    @Test
    void startsEmpty() {
        assertThat(repository.findAll()).isEmpty();
        assertThat(repository.findById("2612.00001")).isEmpty();
    }

    @Test
    void savesANewPaper() {
        assertThat(repository.saveIfAbsent(first)).isTrue();

        assertThat(repository.findById("2612.00001")).contains(first);
        assertThat(repository.findAll()).containsExactly(first);
    }

    @Test
    void keepsTheFirstPaperWhenTheSameIdIsSavedAgain() {
        repository.saveIfAbsent(first);
        RankedPaper again = new RankedPaper(TestPapers.withId("2612.00001"), 0.9);

        assertThat(repository.saveIfAbsent(again)).isFalse();

        assertThat(repository.findById("2612.00001")).contains(first);
        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    void updatesAStoredPaper() {
        repository.saveIfAbsent(first);
        RankedPaper rescored = new RankedPaper(first.paper(), 0.9);

        repository.update(rescored);

        assertThat(repository.findById("2612.00001")).contains(rescored);
    }

    @Test
    void updateDoesNotAddAPaperThatIsNotStored() {
        repository.update(first);

        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void findAllReturnsEveryPaperAsACopy() {
        repository.saveIfAbsent(first);
        repository.saveIfAbsent(second);

        var all = repository.findAll();
        repository.saveIfAbsent(new RankedPaper(TestPapers.withId("2612.00003"), 0.1));

        assertThat(all).containsExactlyInAnyOrder(first, second);
        assertThatThrownBy(() -> all.add(first)).isInstanceOf(UnsupportedOperationException.class);
    }
}
