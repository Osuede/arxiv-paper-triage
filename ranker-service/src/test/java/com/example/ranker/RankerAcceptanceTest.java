package com.example.ranker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.example.ranker.application.PaperConsumer;
import com.example.ranker.application.PaperFetched;
import com.example.ranker.domain.PaperRepository;

/**
 * Acceptance tests for the ranker's criteria in spec section 8: AC-8 to AC-14, AC-15b, AC-16,
 * AC-17 and the ranker half of AC-18. The whole application runs with spring-kafka-test's
 * embedded broker and the settings of application.yml (keyword scorer, threshold 0.5).
 *
 * <p>AC-15b and AC-16 put real messages on the broker and wait for the listener thread. The
 * other criteria hand each event straight to the Kafka listener method ({@link PaperConsumer#on}),
 * which returns only when scoring, storing and announcing are done, so they need no waiting.
 * The store and the profile live as long as the application, so every test sets its own profile
 * and uses its own category and paper ids.
 */
@SpringBootTest
@AutoConfigureMockMvc
@EmbeddedKafka
@TestPropertySource(properties = "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
@ExtendWith(OutputCaptureExtension.class)
class RankerAcceptanceTest {

    private static final String TOPIC = "papers.fetched";
    private static final String DLT = "papers.fetched.DLT";
    private static final Instant NOON = Instant.parse("2026-12-10T12:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private PaperConsumer consumer;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private KafkaListenerEndpointRegistry listeners;

    /** The real in-memory repository, watched so one test can make it fail. */
    @MockitoSpyBean
    private PaperRepository papers;

    @BeforeEach
    void listenerHasItsPartitions() {
        for (MessageListenerContainer container : listeners.getListenerContainers()) {
            ContainerTestUtils.waitForAssignment(container, 3);
        }
    }

    @Test
    void ac8_keywordScoresAreTheShareOfMatchedWeight() throws Exception {
        setProfile("{\"keywords\": {\"genomics\": 3, \"transformer\": 1}}");

        arrive("2612.08001", "Genomics of maize", "We study yields.", "ac8");
        arrive("2612.08002", "A transformer for genomics", "We study yields.", "ac8");
        arrive("2612.08003", "Protein folding", "We study shapes.", "ac8");

        mvc.perform(get("/api/papers/2612.08001")).andExpect(jsonPath("$.score").value(0.75));
        mvc.perform(get("/api/papers/2612.08002")).andExpect(jsonPath("$.score").value(1.0));
        mvc.perform(get("/api/papers/2612.08003")).andExpect(jsonPath("$.score").value(0.0));
    }

    @Test
    void ac9_aRedeliveredEventIsStoredAndAnnouncedOnce(CapturedOutput output) throws Exception {
        setProfile("{\"keywords\": {\"genomics\": 1}}");
        PaperFetched event = event("2612.09001", "Genomics at scale", "Abstract", "ac9", NOON);

        consumer.on(event);
        consumer.on(event); // Kafka delivers the same record again

        mvc.perform(get("/api/papers").param("category", "ac9"))
                .andExpect(jsonPath("$.length()").value(1));
        assertThat(count(output, "Relevant paper 2612.09001 ")).isEqualTo(1);
    }

    @Test
    void ac10_onlyAPaperReachingTheThresholdIsAnnounced(CapturedOutput output) throws Exception {
        setProfile("{\"keywords\": {\"genomics\": 3, \"transformer\": 1}}");

        arrive("2612.10001", "Genomics of maize", "", "ac10");     // 0.75
        arrive("2612.10002", "Transformer models", "", "ac10");    // 0.25

        assertThat(output).contains("Relevant paper 2612.10001 (score 0.75): Genomics of maize");
        assertThat(output).doesNotContain("Relevant paper 2612.10002");
    }

    @Test
    void ac11_listsBestFirstWithMinScoreAndLimit() throws Exception {
        setProfile("{\"keywords\": {\"alpha\": 2, \"beta\": 4, \"gamma\": 3, \"delta\": 1}}");
        arrive("2612.11001", "Alpha only", "", "ac11");               // 2 / 10
        arrive("2612.11002", "Alpha beta gamma", "", "ac11");         // 9 / 10
        arrive("2612.11003", "Alpha gamma delta", "", "ac11");        // 6 / 10

        mvc.perform(get("/api/papers").param("category", "ac11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].score").value(contains(0.9, 0.6, 0.2)));
        mvc.perform(get("/api/papers").param("category", "ac11").param("minScore", "0.5"))
                .andExpect(jsonPath("$[*].score").value(contains(0.9, 0.6)));
        mvc.perform(get("/api/papers").param("category", "ac11").param("limit", "1"))
                .andExpect(jsonPath("$[*].score").value(contains(0.9)));
    }

    @Test
    void ac12_anInvalidProfileIsRejectedAndTheOldOneStays() throws Exception {
        setProfile("{\"keywords\": {\"genomics\": 3}}");

        putProfile("{\"keywords\": {}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE"))
                .andExpect(jsonPath("$.message").value("A profile needs at least 1 keyword"));
        putProfile("{\"keywords\": {\"genomics\": 0}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE"))
                .andExpect(jsonPath("$.message")
                        .value("The weight of 'genomics' must be greater than 0 and at most 10, but was 0.0"));

        mvc.perform(get("/api/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keywords.length()").value(1))
                .andExpect(jsonPath("$.keywords.genomics").value(3.0));
    }

    @Test
    void ac13_aNewProfileRescoresStoredPapersWithoutAnnouncing(CapturedOutput output) throws Exception {
        setProfile("{\"keywords\": {\"genomics\": 1}}");
        arrive("2612.13001", "Genomics study", "", "ac13");       // 1.0 now
        arrive("2612.13002", "Transformer study", "", "ac13");    // 0.0 now
        mvc.perform(get("/api/papers").param("category", "ac13"))
                .andExpect(jsonPath("$[*].paperId").value(contains("2612.13001", "2612.13002")));

        setProfile("{\"keywords\": {\"transformer\": 1}}");

        mvc.perform(get("/api/papers").param("category", "ac13"))
                .andExpect(jsonPath("$[*].paperId").value(contains("2612.13002", "2612.13001")))
                .andExpect(jsonPath("$[*].score").value(contains(1.0, 0.0)));
        assertThat(output).doesNotContain("Relevant paper 2612.13002");
    }

    @Test
    void ac14_anUnknownPaperIs404PaperNotFound() throws Exception {
        mvc.perform(get("/api/papers/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAPER_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No paper with id 'nope' is stored"));
    }

    @Test
    void ac15b_theSampleEventOnTheTopicAppearsInTheListingWithin5Seconds() throws Exception {
        String sample = sampleEvent();

        kafka.send(TOPIC, "2612.01234", sample).get();

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                mvc.perform(get("/api/papers").param("category", "cs.LG").param("limit", "100"))
                        .andExpect(jsonPath("$[*].paperId").value(hasItem("2612.01234"))));
        mvc.perform(get("/api/papers/2612.01234"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Predicting trait stability from genomic markers"))
                .andExpect(jsonPath("$.authors").value(contains("A. Researcher", "B. Scientist")))
                .andExpect(jsonPath("$.category").value("cs.LG"))
                .andExpect(jsonPath("$.publishedAt").value("2026-12-10T18:00:00Z"))
                .andExpect(jsonPath("$.link").value("http://arxiv.org/abs/2612.01234v1"))
                .andExpect(jsonPath("$.score").isNumber());
    }

    @Test
    void ac16_aBadMessageGoesToTheDeadLetterTopicAndTheNextEventIsStillScored() throws Exception {
        String bad = "{\"eventId\":\"e-16\",\"title\":\"An event without a paperId\"}";
        String good = """
                {"eventId":"e-17","paperId":"2612.16001","title":"After the bad one","summary":"Abstract",
                 "authors":["A. Researcher"],"category":"ac16","publishedAt":"2026-12-10T12:00:00Z",
                 "link":"http://arxiv.org/abs/2612.16001v1"}""";

        // Same partition, so the good event can only be read after the bad one is dealt with.
        kafka.send(TOPIC, 1, "2612.16000", bad).get();
        kafka.send(TOPIC, 1, "2612.16001", good).get();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                mvc.perform(get("/api/papers/2612.16001")).andExpect(status().isOk()));
        Map<String, Object> props = KafkaTestUtils.consumerProps("ac16-dlt-check", "false", broker);
        try (Consumer<String, String> deadLetters = new DefaultKafkaConsumerFactory<>(props,
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            deadLetters.subscribe(List.of(DLT)); // reads from the start (earliest)
            ConsumerRecord<String, String> dead = KafkaTestUtils.getSingleRecord(deadLetters, DLT, Duration.ofSeconds(10));

            assertThat(dead.value()).isEqualTo(bad);
            assertThat(dead.partition()).isEqualTo(1);
        }
    }

    @Test
    void ac17_aFilterOutOfRangeIs400InvalidQuery() throws Exception {
        mvc.perform(get("/api/papers").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"))
                .andExpect(jsonPath("$.message").value("limit must be from 1 to 100, but was 0"));
        mvc.perform(get("/api/papers").param("minScore", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"))
                .andExpect(jsonPath("$.message").value("minScore must be from 0 to 1, but was 2.0"));
        mvc.perform(get("/api/papers").param("limit", "many"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"));
    }

    @Test
    void ac18_anUnknownUrlIs404EndpointNotFound() throws Exception {
        mvc.perform(get("/api/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENDPOINT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No endpoint GET /api/nope"));
        mvc.perform(post("/api/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENDPOINT_NOT_FOUND"));
    }

    @Test
    void aWrongMethodIs405MethodNotAllowed() throws Exception {
        mvc.perform(post("/api/profile"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow"))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.message").value("Method POST is not allowed for /api/profile"));
    }

    @Test
    void aWrongContentTypeIs415UnsupportedMediaType() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.TEXT_PLAIN).content("genomics"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void anUnexpectedFailureIs500InternalErrorWithoutDetails() throws Exception {
        doThrow(new IllegalStateException("store is broken: secret detail")).when(papers).findAll();

        mvc.perform(get("/api/papers"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }

    private void setProfile(String json) throws Exception {
        putProfile(json).andExpect(status().isOk());
    }

    private ResultActions putProfile(String json) throws Exception {
        return mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void arrive(String paperId, String title, String summary, String category) {
        consumer.on(event(paperId, title, summary, category, NOON));
    }

    private static PaperFetched event(String paperId, String title, String summary, String category,
            Instant publishedAt) {
        return new PaperFetched("event-" + paperId, paperId, title, summary, List.of("A. Researcher"), category,
                publishedAt, "http://arxiv.org/abs/" + paperId + "v1");
    }

    private static String sampleEvent() throws IOException {
        try (InputStream sample = RankerAcceptanceTest.class.getResourceAsStream("/paper-fetched-sample.json")) {
            return new String(sample.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int count(CapturedOutput output, String text) {
        Matcher matcher = Pattern.compile(Pattern.quote(text)).matcher(output.getOut());
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }
}
