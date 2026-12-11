package com.example.collector.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class PaperFetchedTest {

    private static final Instant PUBLISHED_AT = Instant.parse("2026-12-10T18:00:00Z");

    @Test
    void keepsEveryField() {
        PaperFetched event = new PaperFetched("7c9e6679-7425-40de-944b-e07fc1f90ae7", "2612.01234", "Title",
                "We study ...", List.of("A. Researcher", "B. Scientist"), "cs.LG", PUBLISHED_AT,
                "http://arxiv.org/abs/2612.01234v1");

        assertThat(event.eventId()).isEqualTo("7c9e6679-7425-40de-944b-e07fc1f90ae7");
        assertThat(event.paperId()).isEqualTo("2612.01234");
        assertThat(event.title()).isEqualTo("Title");
        assertThat(event.summary()).isEqualTo("We study ...");
        assertThat(event.authors()).containsExactly("A. Researcher", "B. Scientist");
        assertThat(event.category()).isEqualTo("cs.LG");
        assertThat(event.publishedAt()).isEqualTo(PUBLISHED_AT);
        assertThat(event.link()).isEqualTo("http://arxiv.org/abs/2612.01234v1");
    }

    @Test
    void copiesTheAuthorListAndKeepsItUnchangeable() {
        List<String> authors = new ArrayList<>(List.of("A. Researcher"));
        PaperFetched event = eventWithAuthors(authors);

        authors.add("Someone else");

        assertThat(event.authors()).containsExactly("A. Researcher");
        assertThatThrownBy(() -> event.authors().add("Someone else"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void missingAuthorsBecomeAnEmptyList() {
        assertThat(eventWithAuthors(null).authors()).isEmpty();
    }

    private static PaperFetched eventWithAuthors(List<String> authors) {
        return new PaperFetched("e1", "2612.01234", "Title", "Abstract", authors, "cs.LG", PUBLISHED_AT, "link");
    }
}
