package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaperTest {

    private static final Instant PUBLISHED_AT = Instant.parse("2026-12-10T18:00:00Z");

    @Test
    void keepsEveryField() {
        Paper paper = new Paper("2612.01234", "Title", "Abstract", List.of("A. Researcher", "B. Scientist"),
                "cs.LG", PUBLISHED_AT, "http://arxiv.org/abs/2612.01234v1");

        assertThat(paper.paperId()).isEqualTo("2612.01234");
        assertThat(paper.title()).isEqualTo("Title");
        assertThat(paper.summary()).isEqualTo("Abstract");
        assertThat(paper.authors()).containsExactly("A. Researcher", "B. Scientist");
        assertThat(paper.category()).isEqualTo("cs.LG");
        assertThat(paper.publishedAt()).isEqualTo(PUBLISHED_AT);
        assertThat(paper.link()).isEqualTo("http://arxiv.org/abs/2612.01234v1");
    }

    @Test
    void copiesTheAuthorListSoLaterChangesDoNotLeakIn() {
        List<String> authors = new ArrayList<>(List.of("A. Researcher"));
        Paper paper = paperWithAuthors(authors);

        authors.add("Someone else");

        assertThat(paper.authors()).containsExactly("A. Researcher");
    }

    @Test
    void theAuthorListCannotBeChanged() {
        Paper paper = paperWithAuthors(List.of("A. Researcher"));

        assertThatThrownBy(() -> paper.authors().add("Someone else"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void missingAuthorsBecomeAnEmptyList() {
        assertThat(paperWithAuthors(null).authors()).isEmpty();
    }

    @Test
    void rejectsAMissingPaperId() {
        assertThatThrownBy(() -> paperWithId(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("paperId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void rejectsABlankPaperId(String paperId) {
        assertThatThrownBy(() -> paperWithId(paperId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("paperId");
    }

    @Test
    void papersWithTheSameValuesAreEqual() {
        assertThat(paperWithId("2612.01234")).isEqualTo(paperWithId("2612.01234"));
        assertThat(paperWithId("2612.01234")).isNotEqualTo(paperWithId("2612.09999"));
    }

    private static Paper paperWithAuthors(List<String> authors) {
        return new Paper("2612.01234", "Title", "Abstract", authors, "cs.LG", PUBLISHED_AT, "link");
    }

    private static Paper paperWithId(String paperId) {
        return new Paper(paperId, "Title", "Abstract", List.of("A. Researcher"), "cs.LG", PUBLISHED_AT, "link");
    }
}
