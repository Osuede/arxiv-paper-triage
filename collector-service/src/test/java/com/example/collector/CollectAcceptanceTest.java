package com.example.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.collector.domain.FakePaperSource;
import com.example.collector.domain.Paper;
import com.example.collector.domain.PaperSource;
import com.example.collector.domain.TestPapers;
import com.example.collector.domain.UpstreamUnavailableException;
import com.example.collector.infrastructure.KafkaTopicConfig;
import com.example.collector.infrastructure.MutableClock;
import com.example.collector.infrastructure.RateLimitedPaperSource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Acceptance tests for the collector's criteria in spec section 8: AC-1 to AC-7, AC-15a and the
 * collector half of AC-18. The whole application runs. arXiv is a fake behind the real rate
 * limiter, whose clock the tests move by hand; Kafka is spring-kafka-test's embedded broker.
 */
@SpringBootTest
@AutoConfigureMockMvc
@EmbeddedKafka
@TestPropertySource(properties = "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
@Import(CollectAcceptanceTest.FakeArxiv.class)
class CollectAcceptanceTest {

    private static final MutableClock CLOCK = new MutableClock(Instant.parse("2026-12-11T10:00:00Z"));
    private static final FakePaperSource ARXIV = new FakePaperSource();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TestConfiguration
    static class FakeArxiv {

        /** The real rate limiter around the fake arXiv; primary, so CollectService uses it. */
        @Bean
        @Primary
        PaperSource fakeArxivBehindRateLimiter() {
            return new RateLimitedPaperSource(ARXIV, Duration.ofSeconds(3), CLOCK);
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EmbeddedKafkaBroker broker;

    /**
     * The real KafkaTemplate, watched so tests can check nothing was sent, or make Kafka fail.
     * Spring Boot declares it as KafkaTemplate&lt;?, ?&gt;, so the field must use wildcards too.
     */
    @MockitoSpyBean
    private KafkaTemplate<?, ?> kafkaTemplate;

    private Consumer<String, String> newEvents;

    @BeforeEach
    void startClean() {
        ARXIV.reset();
        CLOCK.advance(Duration.ofMinutes(1)); // every test starts outside the last rate-limit window
        newEvents = consumerAtEndOfTopic();
    }

    @AfterEach
    void closeConsumer() {
        newEvents.close();
    }

    @Test
    void ac1_threeValidPapersArePublishedEachKeyedByItsPaperId() throws Exception {
        ARXIV.returning(TestPapers.withId("2612.10001"), TestPapers.withId("2612.10002"),
                TestPapers.withId("2612.10003"));

        mvc.perform(post("/api/categories/cs.LG/fetch"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.category").value("cs.LG"))
                .andExpect(jsonPath("$.published").value(3))
                .andExpect(jsonPath("$.fetchId").isString());

        List<ConsumerRecord<String, String>> events = readNewEvents(3);
        assertThat(events).extracting(ConsumerRecord::key)
                .containsExactlyInAnyOrder("2612.10001", "2612.10002", "2612.10003");
        for (ConsumerRecord<String, String> event : events) {
            assertThat(JSON.readTree(event.value()).get("paperId").asText()).isEqualTo(event.key());
        }
    }

    @Test
    void ac2_onlyTheValidPaperIsPublished() throws Exception {
        Paper valid = TestPapers.withId("2612.20001");
        Paper noAbstract = new Paper("2612.20002", "No abstract", "", valid.authors(), "cs.LG",
                valid.publishedAt(), "http://arxiv.org/abs/2612.20002v1");
        Paper withdrawn = new Paper("2612.20003", "Withdrawn", "This paper has been withdrawn by the author.",
                valid.authors(), "cs.LG", valid.publishedAt(), "http://arxiv.org/abs/2612.20003v1");
        ARXIV.returning(valid, noAbstract, withdrawn);

        mvc.perform(post("/api/categories/cs.LG/fetch"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.published").value(1));

        assertThat(readNewEvents(1)).extracting(ConsumerRecord::key).containsExactly("2612.20001");
        verify(kafka(), times(1)).send(anyString(), anyString(), anyString());
    }

    @Test
    void ac3_anUnknownCategoryIs404AndNeitherArxivNorKafkaIsUsed() throws Exception {
        mvc.perform(post("/api/categories/xx.YY/fetch"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Category 'xx.YY' is not supported"));

        assertThat(ARXIV.callCount()).isZero();
        assertNothingPublished();
    }

    @Test
    void ac4_arxivNotAnsweringIs502AndNothingIsPublished() throws Exception {
        // The real adapter's 5-second timeout is tested in ArxivPaperSourceTest; here the fake fails as it would.
        ARXIV.returning(TestPapers.withId("2612.40001"))
                .failingWith(new UpstreamUnavailableException("arXiv did not answer within 5 s"));

        mvc.perform(post("/api/categories/cs.LG/fetch"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("arXiv did not answer within 5 s"));

        assertNothingPublished();
    }

    @Test
    void ac5_fetchingAgainOneSecondLaterIs429WithRetryAfter() throws Exception {
        ARXIV.returning(TestPapers.withId("2612.50001"));
        mvc.perform(post("/api/categories/cs.LG/fetch")).andExpect(status().isAccepted());
        CLOCK.advance(Duration.ofSeconds(1));

        mvc.perform(post("/api/categories/cs.LG/fetch"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "2"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.message").value("arXiv may be called again in 2 s"));

        assertThat(ARXIV.callCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "51", "abc"})
    void ac6_aMaxOutsideOneToFiftyIs400InvalidMax(String max) throws Exception {
        mvc.perform(post("/api/categories/cs.LG/fetch").param("max", max))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MAX"))
                .andExpect(jsonPath("$.message").isString());

        assertThat(ARXIV.callCount()).isZero();
    }

    @Test
    void ac7_kafkaNotAcknowledgingIs503() throws Exception {
        // What the Kafka producer reports when delivery.timeout.ms (5 s) passes without an acknowledgement.
        doReturn(CompletableFuture.failedFuture(new org.apache.kafka.common.errors.TimeoutException(
                "Expiring 1 record(s) for papers.fetched-0: 5000 ms has passed since batch creation")))
                .when(kafka()).send(anyString(), anyString(), anyString());
        ARXIV.returning(TestPapers.withId("2612.70001"));

        mvc.perform(post("/api/categories/cs.LG/fetch"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PUBLISH_FAILED"))
                .andExpect(jsonPath("$.message").value("Kafka did not accept the event"));
    }

    @Test
    void ac15a_publishedJsonHasTheFieldsAndTypesOfTheContractSample() throws Exception {
        ARXIV.returning(TestPapers.withId("2612.15001"), TestPapers.withId("2612.15002"));
        JsonNode sample = contractSample();

        mvc.perform(post("/api/categories/cs.LG/fetch")).andExpect(status().isAccepted());

        for (ConsumerRecord<String, String> event : readNewEvents(2)) {
            JsonNode json = JSON.readTree(event.value());
            assertThat(fieldNames(json)).isEqualTo(fieldNames(sample));
            for (String field : fieldNames(sample)) {
                assertThat(json.get(field).getNodeType()).as(field).isEqualTo(sample.get(field).getNodeType());
            }
        }
    }

    @Test
    void ac18_anUnknownUrlIs404EndpointNotFoundForEveryMethod() throws Exception {
        mvc.perform(get("/api/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENDPOINT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No endpoint GET /api/nope"));
        mvc.perform(post("/api/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENDPOINT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No endpoint POST /api/nope"));
    }

    @Test
    void theWrongMethodIs405MethodNotAllowed() throws Exception {
        mvc.perform(get("/api/categories/cs.LG/fetch"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void anUnexpectedFailureIs500WithoutInternalDetails() throws Exception {
        ARXIV.failingWith(new IllegalStateException("secret: user=admin"));

        mvc.perform(post("/api/categories/cs.LG/fetch"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }

    @Test
    void withoutMaxTwentyPapersAreAskedFor() throws Exception {
        mvc.perform(post("/api/categories/stat.ML/fetch")).andExpect(status().isAccepted());

        assertThat(ARXIV.requestedCategories()).containsExactly("stat.ML");
        assertThat(ARXIV.requestedMaxes()).containsExactly(20);
    }

    /** A consumer on every partition of papers.fetched, positioned after the events of earlier tests. */
    private Consumer<String, String> consumerAtEndOfTopic() {
        Map<String, Object> props = KafkaTestUtils.consumerProps("acceptance", "false", broker);
        Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(props,
                new StringDeserializer(), new StringDeserializer()).createConsumer();
        List<TopicPartition> partitions = IntStream.range(0, KafkaTopicConfig.PARTITIONS)
                .mapToObj(p -> new TopicPartition(KafkaTopicConfig.PAPERS_FETCHED, p))
                .toList();
        consumer.assign(partitions);
        consumer.seekToEnd(partitions);
        partitions.forEach(consumer::position); // fix the end offsets now, before the test publishes
        return consumer;
    }

    /** Polls Kafka until {@code expected} new events have arrived, for at most 10 seconds. */
    private List<ConsumerRecord<String, String>> readNewEvents(int expected) {
        List<ConsumerRecord<String, String>> events = new ArrayList<>();
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (events.size() < expected && System.nanoTime() < deadline) {
            newEvents.poll(Duration.ofMillis(200)).forEach(events::add);
        }
        assertThat(events).hasSize(expected);
        return events;
    }

    private void assertNothingPublished() {
        verify(kafka(), never()).send(anyString(), anyString(), anyString());
    }

    /** The spied template with the String types the collector uses. */
    @SuppressWarnings("unchecked")
    private KafkaTemplate<String, String> kafka() {
        return (KafkaTemplate<String, String>) kafkaTemplate;
    }

    private static JsonNode contractSample() throws IOException {
        try (InputStream in = CollectAcceptanceTest.class.getResourceAsStream("/paper-fetched-sample.json")) {
            assertThat(in).as("contract fixture").isNotNull();
            return JSON.readTree(in);
        }
    }

    private static Set<String> fieldNames(JsonNode json) {
        Set<String> names = new HashSet<>();
        json.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
