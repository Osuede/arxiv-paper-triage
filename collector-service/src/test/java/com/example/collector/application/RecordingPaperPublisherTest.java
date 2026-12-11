package com.example.collector.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.collector.domain.PublishFailedException;

/**
 * PaperPublisher is an interface with no code of its own. These tests pin down the recording
 * fake that the application and acceptance tests rely on.
 */
class RecordingPaperPublisherTest {

    @Test
    void remembersPublishedEventsInOrder() {
        RecordingPaperPublisher publisher = new RecordingPaperPublisher();

        publisher.publish(event("2612.00001"));
        publisher.publish(event("2612.00002"));

        assertThat(publisher.published()).extracting(PaperFetched::paperId)
                .containsExactly("2612.00001", "2612.00002");
    }

    @Test
    void failsFromTheGivenAttemptOn() {
        PublishFailedException failure = new PublishFailedException("Kafka is down");
        RecordingPaperPublisher publisher = new RecordingPaperPublisher().failingFrom(2, failure);

        publisher.publish(event("2612.00001"));

        assertThatThrownBy(() -> publisher.publish(event("2612.00002"))).isSameAs(failure);
        assertThatThrownBy(() -> publisher.publish(event("2612.00003"))).isSameAs(failure);
        assertThat(publisher.published()).extracting(PaperFetched::paperId).containsExactly("2612.00001");
    }

    private static PaperFetched event(String paperId) {
        return new PaperFetched("e-" + paperId, paperId, "Title", "Abstract", List.of("A. Researcher"), "cs.LG",
                Instant.parse("2026-12-10T18:00:00Z"), "http://arxiv.org/abs/" + paperId + "v1");
    }
}
