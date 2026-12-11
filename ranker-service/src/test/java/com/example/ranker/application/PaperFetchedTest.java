package com.example.ranker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.json.JsonMapper;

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
        PaperFetched event = event("2612.01234", "Title", "cs.LG", PUBLISHED_AT, authors);

        authors.add("Someone else");

        assertThat(event.authors()).containsExactly("A. Researcher");
        assertThatThrownBy(() -> event.authors().add("Someone else"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void missingAuthorsBecomeAnEmptyList() {
        assertThat(event("2612.01234", "Title", "cs.LG", PUBLISHED_AT, null).authors()).isEmpty();
    }

    @Test
    void theOtherFieldsMayBeMissing() {
        PaperFetched event = new PaperFetched(null, "2612.01234", "Title", null, null, "cs.LG", PUBLISHED_AT, null);

        assertThat(event.eventId()).isNull();
        assertThat(event.summary()).isNull();
        assertThat(event.link()).isNull();
    }

    @Test
    void rejectsAMissingOrBlankPaperId() {
        assertThatThrownBy(() -> event(null, "Title", "cs.LG", PUBLISHED_AT, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("An event needs a paperId");
        assertThatThrownBy(() -> event(" ", "Title", "cs.LG", PUBLISHED_AT, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("An event needs a paperId");
    }

    @Test
    void rejectsAMissingTitleCategoryOrPublishedAt() {
        String message = "Event 2612.01234 needs a title, a category and publishedAt";

        assertThatThrownBy(() -> event("2612.01234", null, "cs.LG", PUBLISHED_AT, List.of())).hasMessage(message);
        assertThatThrownBy(() -> event("2612.01234", "Title", null, PUBLISHED_AT, List.of())).hasMessage(message);
        assertThatThrownBy(() -> event("2612.01234", "Title", "cs.LG", null, List.of())).hasMessage(message);
    }

    @Test
    void readsTheSampleEventOfSpecSection6() throws IOException {
        JsonMapper json = JsonMapper.builder().findAndAddModules().build();

        PaperFetched event;
        try (InputStream sample = getClass().getResourceAsStream("/paper-fetched-sample.json")) {
            event = json.readValue(sample, PaperFetched.class);
        }

        assertThat(event).isEqualTo(new PaperFetched("7c9e6679-7425-40de-944b-e07fc1f90ae7", "2612.01234",
                "Predicting trait stability from genomic markers", "We study ...",
                List.of("A. Researcher", "B. Scientist"), "cs.LG", PUBLISHED_AT, "http://arxiv.org/abs/2612.01234v1"));
    }

    private static PaperFetched event(String paperId, String title, String category, Instant publishedAt,
            List<String> authors) {
        return new PaperFetched("7c9e6679-7425-40de-944b-e07fc1f90ae7", paperId, title, "Abstract", authors,
                category, publishedAt, "http://arxiv.org/abs/2612.01234v1");
    }
}
