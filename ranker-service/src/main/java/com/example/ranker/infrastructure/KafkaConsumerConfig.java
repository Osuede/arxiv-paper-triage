package com.example.ranker.infrastructure;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.converter.JsonMessageConverter;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Kafka for the ranker (spec section 3). The consumer group ({@code ranker-service}) and offset
 * reset ({@code earliest}) are in application.yml; Spring Boot applies the converter and the
 * error handler below to the listener container of {@code PaperConsumer}.
 *
 * <ul>
 *   <li>Declares papers.fetched and papers.fetched.DLT with 3 partitions each. Declaring a
 *       topic that already exists changes nothing.</li>
 *   <li>Reads each record's JSON value into the listener's parameter type, PaperFetched.</li>
 *   <li>A record that cannot be read or scored is moved to papers.fetched.DLT, on the same
 *       partition number, through the KafkaTemplate, and the consumer goes on (AC-16).</li>
 * </ul>
 */
@Configuration
public class KafkaConsumerConfig {

    public static final int PARTITIONS = 3;
    public static final String DEAD_LETTER_SUFFIX = ".DLT";

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    @Bean
    public NewTopic papersFetchedTopic(@Value("${ranker.kafka.topic}") String topic) {
        return TopicBuilder.name(topic).partitions(PARTITIONS).replicas(1).build();
    }

    /** Same partition count as the source topic: a dead letter keeps its partition number. */
    @Bean
    public NewTopic papersFetchedDeadLetterTopic(@Value("${ranker.kafka.topic}") String topic) {
        return TopicBuilder.name(topic + DEAD_LETTER_SUFFIX).partitions(PARTITIONS).replicas(1).build();
    }

    /** Turns the JSON text of a record into the listener's parameter type; unknown fields are ignored. */
    @Bean
    public RecordMessageConverter recordMessageConverter() {
        return new JsonMessageConverter();
    }

    /**
     * No retries: the ranker's work is in memory, so a record that fails once fails again. The
     * destination is set explicitly because spring-kafka's own default is {@code <topic>-dlt}.
     */
    @Bean
    public CommonErrorHandler kafkaErrorHandler(KafkaTemplate<?, ?> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(kafkaTemplate, KafkaConsumerConfig::deadLetterDestination);
        return new DefaultErrorHandler(recoverer, new FixedBackOff(0L, 0L));
    }

    /** {@code <topic>.DLT}, on the partition number the record came from. Logs why it moves. */
    static TopicPartition deadLetterDestination(ConsumerRecord<?, ?> record, Exception failure) {
        TopicPartition destination = new TopicPartition(record.topic() + DEAD_LETTER_SUFFIX, record.partition());
        log.warn("Record {}-{} at offset {} cannot be used and moves to {}: {}", record.topic(), record.partition(),
                record.offset(), destination.topic(), NestedExceptionUtils.getMostSpecificCause(failure).getMessage());
        return destination;
    }
}
