package com.example.collector.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.example.collector.application.CollectService;
import com.example.collector.domain.CategoryNotFoundException;
import com.example.collector.domain.InvalidMaxException;
import com.example.collector.domain.PublishFailedException;
import com.example.collector.domain.RateLimitedException;
import com.example.collector.domain.UpstreamUnavailableException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Turns every failure into an HTTP status and an ApiError body {code, message} (spec section 7),
 * including the request errors Spring detects itself. Nothing internal reaches the client.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(CategoryNotFoundException.class)
    public ResponseEntity<ApiError> categoryNotFound(CategoryNotFoundException e) {
        return error(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", e.getMessage());
    }

    @ExceptionHandler(InvalidMaxException.class)
    public ResponseEntity<ApiError> invalidMax(InvalidMaxException e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_MAX", e.getMessage());
    }

    /** {@code max} is the API's only parameter that must be a number, so a type mismatch is INVALID_MAX. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> maxNotANumber(MethodArgumentTypeMismatchException e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_MAX", e.getName() + " must be a whole number from "
                + CollectService.LOWEST_MAX + " to " + CollectService.HIGHEST_MAX + ", but was '" + e.getValue() + "'");
    }

    @ExceptionHandler(RateLimitedException.class)
    public ResponseEntity<ApiError> rateLimited(RateLimitedException e) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfterSeconds()));
        return error(HttpStatus.TOO_MANY_REQUESTS, headers, "RATE_LIMITED", e.getMessage());
    }

    @ExceptionHandler(UpstreamUnavailableException.class)
    public ResponseEntity<ApiError> upstreamUnavailable(UpstreamUnavailableException e) {
        log.warn("arXiv call failed: {}", e.getMessage(), e);
        return error(HttpStatus.BAD_GATEWAY, "UPSTREAM_UNAVAILABLE", e.getMessage());
    }

    @ExceptionHandler(PublishFailedException.class)
    public ResponseEntity<ApiError> publishFailed(PublishFailedException e) {
        log.warn("Publishing to Kafka failed: {}", e.getMessage(), e);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "PUBLISH_FAILED", e.getMessage());
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiError> endpointNotFound(Exception e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "ENDPOINT_NOT_FOUND",
                "No endpoint " + request.getMethod() + " " + request.getRequestURI());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> methodNotAllowed(HttpRequestMethodNotSupportedException e,
                                                     HttpServletRequest request) {
        // The headers carry Allow: the methods that do work here.
        return error(HttpStatus.METHOD_NOT_ALLOWED, e.getHeaders(), "METHOD_NOT_ALLOWED",
                "Method " + e.getMethod() + " is not allowed for " + request.getRequestURI());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> unsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        // The headers carry Accept: the content types that do work here.
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, e.getHeaders(), "UNSUPPORTED_MEDIA_TYPE",
                "Content type '" + e.getContentType() + "' is not supported");
    }

    /**
     * Any other request error Spring detects keeps its 4xx status, with the status name as code.
     * Everything else is a 500 INTERNAL_ERROR whose details stay in the log.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception e) {
        if (e instanceof ErrorResponse springError && springError.getStatusCode().is4xxClientError()) {
            HttpStatus status = HttpStatus.valueOf(springError.getStatusCode().value());
            return error(status, springError.getHeaders(), status.name(), status.getReasonPhrase());
        }
        log.error("Unexpected error", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred");
    }

    private static ResponseEntity<ApiError> error(HttpStatus status, String code, String message) {
        return error(status, HttpHeaders.EMPTY, code, message);
    }

    /** Every handler answers through here, so every error has the body {code, message}. */
    private static ResponseEntity<ApiError> error(HttpStatus status, HttpHeaders headers, String code,
                                                  String message) {
        return ResponseEntity.status(status).headers(headers).body(new ApiError(code, message));
    }
}
