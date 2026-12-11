package com.example.ranker.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.example.ranker.domain.TestPapers;

class TestEventsTest {

    @Test
    void buildsAnEventWithDefaultsForTheFieldsNotGiven() {
        PaperFetched event = TestEvents.event("2612.00001", "Title", "Abstract");

        assertThat(event.paperId()).isEqualTo("2612.00001");
        assertThat(event.title()).isEqualTo("Title");
        assertThat(event.summary()).isEqualTo("Abstract");
        assertThat(event.authors()).containsExactly("A. Researcher");
        assertThat(event.category()).isEqualTo("cs.LG");
        assertThat(event.publishedAt()).isEqualTo(TestPapers.PUBLISHED_AT);
        assertThat(event.link()).isEqualTo("http://arxiv.org/abs/2612.00001v1");
    }

    @Test
    void givesEveryEventItsOwnId() {
        Instant later = TestPapers.PUBLISHED_AT.plusSeconds(60);
        PaperFetched first = TestEvents.event("2612.00001", "Title", "Abstract", "cs.AI", later);
        PaperFetched second = TestEvents.event("2612.00001", "Title", "Abstract", "cs.AI", later);

        assertThat(first.category()).isEqualTo("cs.AI");
        assertThat(first.publishedAt()).isEqualTo(later);
        assertThat(first.eventId()).isNotEqualTo(second.eventId());
    }
}
