package com.example.collector.domain;

import java.util.List;

/**
 * Port (Adapter and Port pattern): where the collector gets papers from.
 *
 * <p>ArxivPaperSource is the real adapter, RateLimitedPaperSource decorates it, and
 * tests use a fake, so no test depends on the internet.
 */
public interface PaperSource {

    /**
     * Returns at most {@code max} of the newest papers of a category, newest first.
     *
     * @throws RateLimitedException if the source may not be called yet
     * @throws UpstreamUnavailableException if the source fails or does not answer in time
     */
    List<Paper> latest(String category, int max);
}
