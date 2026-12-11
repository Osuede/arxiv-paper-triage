package com.example.collector.web;

/**
 * The body of every error this service returns (spec section 7).
 *
 * @param code    a stable, machine-readable code such as CATEGORY_NOT_FOUND
 * @param message a short explanation for people, without internal details
 */
public record ApiError(String code, String message) {
}
