package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class TestPapersTest {

    @Test
    void buildsAPaperWithDefaultsForTheFieldsNotGiven() {
        Paper paper = TestPapers.paper("2612.00001", "Title", "Abstract");

        assertThat(paper.paperId()).isEqualTo("2612.00001");
        assertThat(paper.title()).isEqualTo("Title");
        assertThat(paper.summary()).isEqualTo("Abstract");
        assertThat(paper.authors()).containsExactly("A. Researcher");
        assertThat(paper.category()).isEqualTo("cs.LG");
        assertThat(paper.publishedAt()).isEqualTo(TestPapers.PUBLISHED_AT);
        assertThat(paper.link()).isEqualTo("http://arxiv.org/abs/2612.00001v1");
    }

    @Test
    void buildsAPaperWithAGivenCategoryAndDate() {
        Instant later = TestPapers.PUBLISHED_AT.plusSeconds(60);

        Paper paper = TestPapers.paper("2612.00002", "Title", "Abstract", "cs.AI", later);

        assertThat(paper.category()).isEqualTo("cs.AI");
        assertThat(paper.publishedAt()).isEqualTo(later);
    }

    @Test
    void buildsAPaperFromAnIdAlone() {
        Paper paper = TestPapers.withId("2612.00003");

        assertThat(paper.title()).isEqualTo("Title of 2612.00003");
        assertThat(paper.summary()).isEqualTo("Abstract of 2612.00003");
    }
}
