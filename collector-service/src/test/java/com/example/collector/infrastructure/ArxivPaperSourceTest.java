package com.example.collector.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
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
 * Tests the arXiv adapter against a local stub HTTP server, never against the real arXiv.
 * The stub serves the saved real arXiv answer or small hand-written feeds.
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
    void parsesTheSavedRealArxivAnswer() throws IOException {
        body = fixture("/arxiv/cs-LG-newest.atom.xml");

        List<Paper> papers = source(TIMEOUT).latest("cs.LG", 5);

        assertThat(papers).extracting(Paper::paperId)
                .containsExactly("2612.17344", "2612.17340", "2612.17321", "2612.17319", "2612.17314");
        Paper first = papers.get(0);
        assertThat(first.title()).isEqualTo("SoPhy: Physically Plausible Video Generation via Self-Distillation");
        assertThat(first.summary()).startsWith("Video diffusion models can synthesize visually realistic scenes")
                .endsWith("representation alignment baselines using large pretrained models.");
        assertThat(first.authors())
                .containsExactly("Md Haider Zama", "David Romero", "Salman Khan", "Ivan Laptev", "Fabio Pizzati");
        assertThat(first.publishedAt()).isEqualTo(Instant.parse("2026-12-10T18:59:55Z"));
        assertThat(first.link()).isEqualTo("http://arxiv.org/abs/2612.17344v1");
        // Its primary category is cs.CV, but the paper keeps the category that was fetched (spec section 5).
        assertThat(papers).extracting(Paper::category).containsOnly("cs.LG");
        assertThat(papers).allSatisfy(paper -> {
            assertThat(paper.link()).isEqualTo("http://arxiv.org/abs/" + paper.paperId() + "v1");
            assertThat(paper.authors()).isNotEmpty();
        });
    }

    @Test
    void asksArxivForTheNewestPapersOfTheCategory() {
        body = feed();

        source(TIMEOUT).latest("stat.ML", 7);

        URI request = lastRequest.get();
        assertThat(request.getPath()).isEqualTo("/api/query");
        assertThat(request.getQuery().split("&")).containsExactlyInAnyOrder(
                "search_query=cat:stat.ML", "sortBy=submittedDate", "sortOrder=descending", "start=0",
                "max_results=7");
    }

    @Test
    void anEmptyFeedGivesNoPapers() {
        body = feed();

        assertThat(source(TIMEOUT).latest("cs.LG", 5)).isEmpty();
    }

    @Test
    void dropsTheVersionFromTheIdButKeepsItInTheLink() {
        body = feed(entry("http://arxiv.org/abs/2612.01234v12", "Title", "Abstract", "2026-12-10T18:00:00Z"));

        Paper paper = source(TIMEOUT).latest("cs.LG", 5).get(0);

        assertThat(paper.paperId()).isEqualTo("2612.01234");
        assertThat(paper.link()).isEqualTo("http://arxiv.org/abs/2612.01234v12");
    }

    @Test
    void turnsLineBreaksInTitleAbstractAndNamesIntoSingleSpaces() {
        body = feed("""
                <entry>
                  <id>http://arxiv.org/abs/2612.01234v1</id>
                  <title>A title that
                    wraps</title>
                  <summary>  This paper has been
                    withdrawn by the author.
                  </summary>
                  <published>2026-12-10T18:00:00Z</published>
                  <author><name>  A.
                    Researcher </name></author>
                </entry>
                """);

        Paper paper = source(TIMEOUT).latest("cs.LG", 5).get(0);

        assertThat(paper.title()).isEqualTo("A title that wraps");
        assertThat(paper.summary()).isEqualTo("This paper has been withdrawn by the author.");
        assertThat(paper.authors()).containsExactly("A. Researcher");
    }

    @Test
    void aMissingAbstractIsLeftForTheFilters() {
        body = feed("""
                <entry>
                  <id>http://arxiv.org/abs/2612.01234v1</id>
                  <title>No abstract</title>
                  <published>2026-12-10T18:00:00Z</published>
                </entry>
                """);

        Paper paper = source(TIMEOUT).latest("cs.LG", 5).get(0);

        assertThat(paper.summary()).isNull();
        assertThat(paper.authors()).isEmpty();
    }

    @Test
    void anErrorStatusIsUpstreamUnavailable() {
        status = 503;

        assertThatThrownBy(() -> source(TIMEOUT).latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv answered HTTP 503");
    }

    @Test
    void anAnswerThatIsNotXmlIsUpstreamUnavailable() {
        body = "<html>Service temporarily unavailable".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> source(TIMEOUT).latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv sent an answer that cannot be read");
    }

    @Test
    void anArxivErrorEntryIsUpstreamUnavailable() {
        body = feed("""
                <entry>
                  <id>http://arxiv.org/api/errors#incorrect_id_format_for_1234</id>
                  <title>Error</title>
                  <summary>incorrect id format for 1234</summary>
                </entry>
                """);

        assertThatThrownBy(() -> source(TIMEOUT).latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv reported an error: incorrect id format for 1234");
    }

    @Test
    void anEntryWithABadDateIsUpstreamUnavailable() {
        body = feed(entry("http://arxiv.org/abs/2612.01234v1", "Title", "Abstract", "yesterday"));

        assertThatThrownBy(() -> source(TIMEOUT).latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessageContaining("2612.01234v1");
    }

    @Test
    void anEntryWhoseIdIsNotAnAbstractUrlIsUpstreamUnavailable() {
        body = feed(entry("urn:something-else", "Title", "Abstract", "2026-12-10T18:00:00Z"));

        assertThatThrownBy(() -> source(TIMEOUT).latest("cs.LG", 5))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessageContaining("urn:something-else");
    }

    @Test
    void refusesAFeedWithADoctypeSoNoExternalEntityIsRead() {
        body = """
                <?xml version="1.0"?>
                <!DOCTYPE feed [<!ENTITY secret SYSTEM "file:///etc/passwd">]>
                <feed xmlns="http://www.w3.org/2005/Atom"><title>&secret;</title></feed>
                """.getBytes(StandardCharsets.UTF_8);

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

    private static byte[] feed(String... entries) {
        return ("""
                <?xml version="1.0" encoding="UTF-8"?>
                <feed xmlns="http://www.w3.org/2005/Atom">
                %s
                </feed>
                """.formatted(String.join("\n", entries))).getBytes(StandardCharsets.UTF_8);
    }

    private static String entry(String id, String title, String summary, String published) {
        return """
                <entry>
                  <id>%s</id>
                  <title>%s</title>
                  <summary>%s</summary>
                  <published>%s</published>
                  <author><name>A. Researcher</name></author>
                </entry>
                """.formatted(id, title, summary, published);
    }

    private static byte[] fixture(String path) throws IOException {
        try (InputStream in = ArxivPaperSourceTest.class.getResourceAsStream(path)) {
            assertThat(in).as("fixture " + path).isNotNull();
            return in.readAllBytes();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
