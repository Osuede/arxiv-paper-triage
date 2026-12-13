package com.example.collector.infrastructure;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.example.collector.domain.Paper;
import com.example.collector.domain.PaperSource;
import com.example.collector.domain.UpstreamUnavailableException;

/**
 * Adapter (Adapter and Port pattern): turns arXiv's Atom API into the PaperSource port, so
 * arXiv stays inside this adapter. This class does the HTTP side; ArxivFeedParser reads the feed.
 *
 * <p>Any failure, including no complete answer within {@code timeout}, becomes an
 * UpstreamUnavailableException.
 */
public class ArxivPaperSource implements PaperSource {

    private final HttpClient http;
    private final String baseUrl;
    private final Duration timeout;
    private final ArxivFeedParser parser = new ArxivFeedParser();

    public ArxivPaperSource(HttpClient http, String baseUrl, Duration timeout) {
        this.http = Objects.requireNonNull(http, "http");
        this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl");
        this.timeout = Objects.requireNonNull(timeout, "timeout");
        if (baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl must not be blank");
        }
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("timeout must be positive, but was " + timeout);
        }
    }

    @Override
    public List<Paper> latest(String category, int max) {
        HttpRequest request = HttpRequest.newBuilder(queryUri(category, max))
                .header("Accept", "application/atom+xml")
                .GET()
                .build();
        HttpResponse<byte[]> response = send(request);
        if (response.statusCode() != 200) {
            throw new UpstreamUnavailableException("arXiv answered HTTP " + response.statusCode());
        }
        return parser.parse(response.body(), category);
    }

    private URI queryUri(String category, int max) {
        String query = "search_query=" + URLEncoder.encode("cat:" + category, StandardCharsets.UTF_8)
                + "&sortBy=submittedDate&sortOrder=descending&start=0&max_results=" + max;
        return URI.create(baseUrl + "?" + query);
    }

    /** Waits at most {@code timeout} for the whole answer, body included. */
    private HttpResponse<byte[]> send(HttpRequest request) {
        CompletableFuture<HttpResponse<byte[]>> answer = http.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        try {
            return answer.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            answer.cancel(true);
            throw new UpstreamUnavailableException("arXiv did not answer within " + describe(timeout), e);
        } catch (ExecutionException e) {
            throw new UpstreamUnavailableException("arXiv could not be reached", e.getCause());
        } catch (InterruptedException e) {
            answer.cancel(true);
            Thread.currentThread().interrupt();
            throw new UpstreamUnavailableException("Interrupted while waiting for arXiv", e);
        }
    }

    private static String describe(Duration duration) {
        long millis = duration.toMillis();
        return millis % 1000 == 0 ? (millis / 1000) + " s" : millis + " ms";
    }
}
