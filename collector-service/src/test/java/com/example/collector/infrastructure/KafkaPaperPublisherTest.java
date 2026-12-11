package com.example.collector.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import com.example.collector.application.PaperFetched;
import com.example.collector.domain.PublishFailedException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class KafkaPaperPublisherTest {

    /** The event of the spec's sample (section 6), as saved in paper-fetched-sample.json. */
    static final PaperFetched SAMPLE_EVENT = new PaperFetched("7c9e6679-7425-40de-944b-e07fc1f90ae7", "2612.01234",
            "Predicting trait stability from genomic markers", "We study ...", List.of("A. Researcher", "B. Scientist"),
            "cs.LG", Instant.parse("2026-12-10T18:00:00Z"), "http://arxiv.org/abs/2612.01234v1");

    private static final ObjectMapper JSON = new ObjectMapper();

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final KafkaPaperPublisher publisher = new KafkaPaperPublisher(kafka, "papers.fetched", Duration.ofSeconds(5));

    @Test
    void sendsTheEventToTheTopicKeyedByPaperId() {
        whenSent().thenReturn(acknowledged());

        publisher.publish(SAMPLE_EVENT);

        verify(kafka).send(eq("papers.fetched"), eq("2612.01234"), anyString());
    }

    @Test
    void theJsonIsExactlyTheContractSample() throws IOException {
        whenSent().thenReturn(acknowledged());

        publisher.publish(SAMPLE_EVENT);

        assertThat(JSON.readTree(sentJson())).isEqualTo(contractSample());
    }

    @Test
    void datesAreIsoStringsNotNumbers() throws IOException {
        whenSent().thenReturn(acknowledged());

        publisher.publish(SAMPLE_EVENT);

        JsonNode publishedAt = JSON.readTree(sentJson()).get("publishedAt");
        assertThat(publishedAt.isTextual()).isTrue();
        assertThat(publishedAt.asText()).isEqualTo("2026-12-10T18:00:00Z");
    }

    @Test
    void noAcknowledgementWithinTheTimeoutIsPublishFailed() {
        // The acknowledgement never comes; a short timeout keeps the test fast. Nothing sleeps.
        KafkaPaperPublisher quick = new KafkaPaperPublisher(kafka, "papers.fetched", Duration.ofMillis(50));
        whenSent().thenReturn(new CompletableFuture<>());

        assertThatThrownBy(() -> quick.publish(SAMPLE_EVENT))
                .isInstanceOf(PublishFailedException.class)
                .hasMessage("Kafka did not acknowledge the event within 50 ms");
    }

    @Test
    void aRefusedSendIsPublishFailedWithTheCause() {
        RuntimeException cause = new org.apache.kafka.common.errors.TimeoutException("Expiring 1 record");
        whenSent().thenReturn(CompletableFuture.failedFuture(cause));

        assertThatThrownBy(() -> publisher.publish(SAMPLE_EVENT))
                .isInstanceOf(PublishFailedException.class)
                .hasMessage("Kafka did not accept the event")
                .hasCause(cause);
    }

    @Test
    void aSendThatFailsAtOnceIsPublishFailed() {
        KafkaException cause = new KafkaException("Send failed");
        whenSent().thenThrow(cause);

        assertThatThrownBy(() -> publisher.publish(SAMPLE_EVENT))
                .isInstanceOf(PublishFailedException.class)
                .hasCause(cause);
    }

    @Test
    void beingInterruptedWhileWaitingIsPublishFailedAndKeepsTheInterrupt() {
        whenSent().thenReturn(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        assertThrows(PublishFailedException.class, () -> publisher.publish(SAMPLE_EVENT));
        assertThat(Thread.interrupted()).as("interrupt flag kept (and cleared here)").isTrue();
    }

    @Test
    void rejectsInvalidSettings() {
        assertThatThrownBy(() -> new KafkaPaperPublisher(null, "t", Duration.ofSeconds(5)))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new KafkaPaperPublisher(kafka, null, Duration.ofSeconds(5)))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new KafkaPaperPublisher(kafka, "t", Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** The §6 sample event as a JSON tree, read from the shared contract fixture. */
    static JsonNode contractSample() throws IOException {
        try (InputStream in = KafkaPaperPublisherTest.class.getResourceAsStream("/paper-fetched-sample.json")) {
            assertThat(in).as("contract fixture").isNotNull();
            return JSON.readTree(in);
        }
    }

    private org.mockito.stubbing.OngoingStubbing<CompletableFuture<SendResult<String, String>>> whenSent() {
        return when(kafka.send(anyString(), anyString(), anyString()));
    }

    private static CompletableFuture<SendResult<String, String>> acknowledged() {
        return CompletableFuture.completedFuture(null);
    }

    private String sentJson() {
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(anyString(), anyString(), json.capture());
        return json.getValue();
    }
}
