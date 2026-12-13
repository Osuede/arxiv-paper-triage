package com.example.collector.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.collector.domain.Paper;
import com.example.collector.domain.UpstreamUnavailableException;
import com.sun.net.httpserver.HttpServer;

/**
 * Tests the HTTP side of the arXiv adapter against a local stub HTTP server, never against the
 * real arXiv. Reading the feed itself is tested in ArxivFeedParserTest.
 */
class ArxivPaperSourceTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final ExecutorService serverThreads = Executors.newCachedThreadPool();
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final AtomicReference<URI> lastRequest = new AtomicReference<>();
    private final CountDownLatch releaseStub = new CountDownLatch(1);
    private HttpServer server;

    private volatile int status = 200;
    private volatile byte[] body = new byte[0];
    private volatile boolean neverAnswer;

    @BeforeEach
    void startStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/query", exchange -> {
            lastRequest.set(exchange.getRequestURI());
            if (neverAnswer) {
                awaitQuietly(releaseStub);
            }
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.setExecutor(serverThreads);
        server.start();
    }

    @AfterEach
    void stopStub() {
        releaseStub.countDown();
        server.stop(0);
        serverThreads.shutdownNow();
        http.shutdownNow();
    }

    @Test
    void returnsThePapersOfTheAnswer() throws IOException {
        body = ArxivFeedParserTest.savedArxivAnswer();

        List<Paper> papers = source(TIMEOUT).latest("cs.LG", 5);

        // ArxivFeedParserTest checks every field; here it is enough that the answer was parsed.
        assertThat(papers).extracting(Paper::paperId)
                .containsExactly("2612.17344", "2612.17340", "2612.17321", "2612.17319", "2612.17314");
        assertThat(papers).extracting(Paper::category).containsOnly("cs.LG");
    }

    @Test
    void asksArxivForTheNewestPapersOfTheCategory() {
        body = ArxivFeedParserTest.feed();

        source(TIMEOUT).latest("stat.ML", 7);

        URI request = lastRequest.get();
        assertThat(request.getPath()).isEqualTo("/api/query");
        assertThat(request.getQuery().split("&")).containsExactlyInAnyOrder(
                "search_query=cat:stat.ML", "sortBy=submittedDate", "sortOrder=descending", "start=0",
                "max_results=7");
    }

    @Test
    void anErrorStatusIsUpstreamUnavailable() {
        status = 503;

        assertThatThrownBy(() -> source(TIMEOUT).latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv answered HTTP 503");
    }

    @Test
    void anAnswerThatCannotBeParsedIsUpstreamUnavailable() {
        body = "<html>Service temporarily unavailable".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> source(TIMEOUT).latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv sent an answer that cannot be read");
    }

    @Test
    void noAnswerWithinTheTimeoutIsUpstreamUnavailable() {
        // The stub never answers; a short timeout keeps the test fast. Nothing sleeps.
        neverAnswer = true;

        assertThatThrownBy(() -> source(Duration.ofMillis(50)).latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv did not answer within 50 ms");
    }

    @Test
    void anUnreachableServerIsUpstreamUnavailable() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }
        ArxivPaperSource source = new ArxivPaperSource(http, "http://127.0.0.1:" + closedPort + "/api/query", TIMEOUT);

        assertThatThrownBy(() -> source.latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv could not be reached");
    }

    @Test
    void rejectsInvalidSettings() {
        assertThatThrownBy(() -> new ArxivPaperSource(null, "http://x", TIMEOUT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ArxivPaperSource(http, " ", TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ArxivPaperSource(http, "http://x", Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private ArxivPaperSource source(Duration timeout) {
        InetSocketAddress address = server.getAddress();
        return new ArxivPaperSource(http,
                "http://" + address.getHostString() + ":" + address.getPort() + "/api/query", timeout);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
