package com.example.collector.application;

/**
 * The result of a fetch, returned with 202 (spec section 7).
 *
 * @param fetchId   a random UUID that identifies the request in the collector's log
 * @param category  the fetched category
 * @param published how many events were published
 */
public record CollectAccepted(String fetchId, String category, int published) {
}
