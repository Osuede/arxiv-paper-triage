package com.example.ranker.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.messaging.Message;

import com.example.ranker.application.PaperFetched;

/** Calls the bean methods directly, without Spring. The broker side is in KafkaConsumerIntegrationTest. */
@ExtendWith(OutputCaptureExtension.class)
class KafkaConsumerConfigTest {

    private final KafkaConsumerConfig config = new KafkaConsumerConfig();

    @Test
    void declaresTheTopicWithThreePartitions() {
        NewTopic topic = config.papersFetchedTopic("papers.fetched");

        assertThat(topic.name()).isEqualTo("papers.fetched");
        assertThat(topic.numPartitions()).isEqualTo(3);
        assertThat(topic.replicationFactor()).isEqualTo((short) 1);
    }

    @Test
    void declaresTheDeadLetterTopicWithTheSamePartitionCount() {
        NewTopic topic = config.papersFetchedDeadLetterTopic("papers.fetched");

        assertThat(topic.name()).isEqualTo("papers.fetched.DLT");
        assertThat(topic.numPartitions()).isEqualTo(3);
        assertThat(topic.replicationFactor()).isEqualTo((short) 1);
    }

    @Test
    void theConverterReadsTheSampleEventIntoPaperFetched() throws IOException {
        String json;
        try (InputStream sample = getClass().getResourceAsStream("/paper-fetched-sample.json")) {
            json = new String(sample.readAllBytes(), StandardCharsets.UTF_8);
        }
        ConsumerRecord<String, String> record = new ConsumerRecord<>("papers.fetched", 0, 0L, "2612.01234", json);
        RecordMessageConverter converter = config.recordMessageConverter();

        Message<?> message = converter.toMessage(record, null, null, PaperFetched.class);

        assertThat(message.getPayload()).isEqualTo(new PaperFetched("7c9e6679-7425-40de-944b-e07fc1f90ae7",
                "2612.01234", "Predicting trait stability from genomic markers", "We study ...",
                List.of("A. Researcher", "B. Scientist"), "cs.LG", Instant.parse("2026-12-10T18:00:00Z"),
                "http://arxiv.org/abs/2612.01234v1"));
    }

    @Test
    void theConverterIgnoresFieldsItDoesNotKnow() {
        String json = "{\"paperId\":\"2612.00001\",\"title\":\"Title\",\"category\":\"cs.LG\","
                + "\"publishedAt\":\"2026-12-10T18:00:00Z\",\"newField\":42}";
        ConsumerRecord<String, String> record = new ConsumerRecord<>("papers.fetched", 0, 0L, "2612.00001", json);

        Message<?> message = config.recordMessageConverter().toMessage(record, null, null, PaperFetched.class);

        assertThat(((PaperFetched) message.getPayload()).paperId()).isEqualTo("2612.00001");
    }

    @Test
    void aDeadLetterGoesToTheDltTopicOnTheSamePartitionAndTheReasonIsLogged(CapturedOutput output) {
        ConsumerRecord<String, String> record = new ConsumerRecord<>("papers.fetched", 2, 7L, "key", "not JSON");
        Exception failure = new RuntimeException("Listener failed", new IllegalArgumentException("An event needs a paperId"));

        TopicPartition destination = KafkaConsumerConfig.deadLetterDestination(record, failure);

        assertThat(destination).isEqualTo(new TopicPartition("papers.fetched.DLT", 2));
        assertThat(output).contains(
                "Record papers.fetched-2 at offset 7 cannot be used and moves to papers.fetched.DLT: An event needs a paperId");
    }

    @Test
    void theErrorHandlerIsTheDefaultOneWithADeadLetterRecoverer() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);

        CommonErrorHandler handler = config.kafkaErrorHandler(kafka);

        assertThat(handler).isInstanceOf(DefaultErrorHandler.class);
    }
}
