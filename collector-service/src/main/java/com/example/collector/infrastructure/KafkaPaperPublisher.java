package com.example.collector.infrastructure;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import com.example.collector.application.PaperFetched;
import com.example.collector.application.PaperPublisher;
import com.example.collector.domain.PublishFailedException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Adapter (Adapter and Port pattern): publishes PaperFetched events to Kafka as JSON, keyed by
 * paperId, and returns only once Kafka acknowledges, waiting at most {@code timeout}.
 */
public class KafkaPaperPublisher implements PaperPublisher {

    /**
     * The JSON format is the contract with the ranker (spec section 6), so this class owns its
     * settings instead of following the application's ObjectMapper: dates are ISO-8601 strings.
     */
    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private final KafkaTemplate<String, String> kafka;
    private final String topic;
    private final Duration timeout;

    public KafkaPaperPublisher(KafkaTemplate<String, String> kafka, String topic, Duration timeout) {
        this.kafka = Objects.requireNonNull(kafka, "kafka");
        this.topic = Objects.requireNonNull(topic, "topic");
        this.timeout = Objects.requireNonNull(timeout, "timeout");
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("timeout must be positive, but was " + timeout);
        }
    }

    @Override
    public void publish(PaperFetched event) {
        String json = toJson(Objects.requireNonNull(event, "event"));
        CompletableFuture<SendResult<String, String>> acknowledgement;
        try {
            acknowledgement = kafka.send(topic, event.paperId(), json);
        } catch (org.springframework.kafka.KafkaException | org.apache.kafka.common.KafkaException e) {
            throw new PublishFailedException("Kafka did not accept the event", e);
        }
        try {
            acknowledgement.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new PublishFailedException("Kafka did not acknowledge the event within " + describe(timeout), e);
        } catch (ExecutionException e) {
            throw new PublishFailedException("Kafka did not accept the event", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PublishFailedException("Interrupted while waiting for Kafka", e);
        }
    }

    private static String toJson(PaperFetched event) {
        try {
            return JSON.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("A PaperFetched event could not be written as JSON", e);
        }
    }

    private static String describe(Duration duration) {
        long millis = duration.toMillis();
        return millis % 1000 == 0 ? (millis / 1000) + " s" : millis + " ms";
    }
}
