package com.example.collector.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.TestPropertySource;

import com.example.collector.application.PaperPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The publisher as Spring wires it, against spring-kafka-test's embedded broker (no Docker).
 * No topic is pre-created here: KafkaTopicConfig must create papers.fetched.
 */
@SpringBootTest
@EmbeddedKafka
@TestPropertySource(properties = "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
class KafkaPaperPublisherIntegrationTest {

    @Autowired
    private PaperPublisher publisher;

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Test
    void publishesTheContractJsonToPapersFetchedKeyedByPaperId() throws Exception {
        publisher.publish(KafkaPaperPublisherTest.SAMPLE_EVENT);

        Map<String, Object> props = KafkaTestUtils.consumerProps("publisher-check", "false", broker);
        try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(props,
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            consumer.subscribe(List.of(KafkaTopicConfig.PAPERS_FETCHED)); // reads from the start (earliest)
            ConsumerRecord<String, String> record =
                    KafkaTestUtils.getSingleRecord(consumer, KafkaTopicConfig.PAPERS_FETCHED, Duration.ofSeconds(10));

            assertThat(record.key()).isEqualTo("2612.01234");
            assertThat(new ObjectMapper().readTree(record.value()))
                    .isEqualTo(KafkaPaperPublisherTest.contractSample());
        }
    }

    @Test
    void papersFetchedIsCreatedWithThreePartitions() throws Exception {
        try (Admin admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString()))) {
            TopicDescription topic = admin.describeTopics(List.of(KafkaTopicConfig.PAPERS_FETCHED))
                    .allTopicNames().get().get(KafkaTopicConfig.PAPERS_FETCHED);

            assertThat(topic.partitions()).hasSize(3);
        }
    }
}
