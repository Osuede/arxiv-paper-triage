package com.example.ranker.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.example.ranker.domain.PaperRepository;
import com.example.ranker.domain.RankedPaper;

/**
 * The Kafka side as Spring wires it, against spring-kafka-test's embedded broker (no Docker).
 * No topic is pre-created here: KafkaConsumerConfig must create both. Waiting uses Mockito's
 * {@code timeout}, which returns as soon as the call has happened.
 */
@SpringBootTest
@EmbeddedKafka
@TestPropertySource(properties = "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
class KafkaConsumerIntegrationTest {

    private static final String TOPIC = "papers.fetched";
    private static final String DLT = "papers.fetched.DLT";

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @MockitoSpyBean
    private PaperRepository papers;

    @Test
    void bothTopicsAreCreatedWithThreePartitions() throws Exception {
        try (Admin admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString()))) {
            Map<String, TopicDescription> topics = admin.describeTopics(List.of(TOPIC, DLT)).allTopicNames().get();

            assertThat(topics.get(TOPIC).partitions()).hasSize(3);
            assertThat(topics.get(DLT).partitions()).hasSize(3);
        }
    }

    @Test
    void aJsonEventOnTheTopicIsReadAndStored() throws Exception {
        String json = """
                {"eventId":"e-1","paperId":"2612.20001","title":"Genomics","summary":"Abstract",
                 "authors":["A. Researcher"],"category":"cs.LG","publishedAt":"2026-12-10T18:00:00Z",
                 "link":"http://arxiv.org/abs/2612.20001v1"}""";

        kafka.send(TOPIC, "2612.20001", json).get();

        verify(papers, timeout(10_000)).saveIfAbsent(argThat(stored -> isPaper(stored, "2612.20001")));
        assertThat(papers.findById("2612.20001")).map(r -> r.paper().category()).contains("cs.LG");
    }

    @Test
    void anUnreadableRecordMovesToTheDeadLetterTopicOnTheSamePartition() throws Exception {
        kafka.send(TOPIC, 2, "bad-key", "this is not JSON").get();

        Map<String, Object> props = KafkaTestUtils.consumerProps("dlt-check", "false", broker);
        try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(props,
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            consumer.subscribe(List.of(DLT)); // reads from the start (earliest)
            ConsumerRecord<String, String> dead = KafkaTestUtils.getSingleRecord(consumer, DLT, Duration.ofSeconds(10));

            assertThat(dead.partition()).isEqualTo(2);
            assertThat(dead.key()).isEqualTo("bad-key");
            assertThat(dead.value()).isEqualTo("this is not JSON");
            Header reason = dead.headers().lastHeader(KafkaHeaders.DLT_EXCEPTION_MESSAGE);
            assertThat(reason).isNotNull();
            assertThat(new String(reason.value(), StandardCharsets.UTF_8)).isNotBlank();
        }
    }

    private static boolean isPaper(RankedPaper stored, String paperId) {
        return stored != null && stored.paper().paperId().equals(paperId);
    }
}
