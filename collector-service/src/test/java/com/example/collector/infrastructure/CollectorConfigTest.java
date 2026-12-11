package com.example.collector.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import com.example.collector.application.PaperPublisher;
import com.example.collector.domain.CategoryCatalog;
import com.example.collector.domain.EmptyAbstractFilter;
import com.example.collector.domain.PaperFilter;
import com.example.collector.domain.PaperSource;
import com.example.collector.domain.RateLimitedException;
import com.example.collector.domain.TestPapers;
import com.example.collector.domain.UpstreamUnavailableException;

/** Calls the bean methods directly, without Spring, to check how the collector is put together. */
class CollectorConfigTest {

    private final CollectorConfig config = new CollectorConfig();

    @Test
    void theFilterChainDropsEmptyAbstractsFirstThenWithdrawnPapers() {
        PaperFilter chain = config.paperFilter();

        assertThat(chain).isInstanceOf(EmptyAbstractFilter.class);
        assertThat(chain.accepts(TestPapers.withSummary("We study ..."))).isTrue();
        assertThat(chain.accepts(TestPapers.withSummary(" "))).isFalse();
        assertThat(chain.accepts(TestPapers.withSummary("This paper has been withdrawn."))).isFalse();
    }

    @Test
    void thePaperSourceIsArxivInsideTheRateLimiter() throws IOException {
        // Points at a closed local port, never at the real arXiv.
        MutableClock clock = new MutableClock(Instant.parse("2026-12-11T10:00:00Z"));
        PaperSource source = config.paperSource("http://127.0.0.1:" + closedPort() + "/api/query",
                Duration.ofSeconds(5), Duration.ofSeconds(3), clock);

        assertThat(source).isInstanceOf(RateLimitedPaperSource.class);
        // The first call reaches the arXiv adapter, which cannot connect...
        assertThatThrownBy(() -> source.latest("cs.LG", 5)).isInstanceOf(UpstreamUnavailableException.class);
        // ...and the decorator refuses the second one, within 3 seconds.
        assertThatThrownBy(() -> source.latest("cs.LG", 5)).isInstanceOf(RateLimitedException.class);
    }

    @Test
    void thePublisherIsTheKafkaAdapter() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);

        PaperPublisher publisher = config.paperPublisher(kafka, Duration.ofSeconds(5));

        assertThat(publisher).isInstanceOf(KafkaPaperPublisher.class);
    }

    @Test
    void theClockIsUtc() {
        assertThat(config.clock().getZone()).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    void buildsTheCollectService() {
        PaperPublisher publisher = event -> { };

        assertThat(config.collectService(new CategoryCatalog(), (category, max) -> java.util.List.of(),
                config.paperFilter(), publisher)).isNotNull();
        assertThat(config.categoryCatalog()).isNotNull();
    }

    private static int closedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }
}
