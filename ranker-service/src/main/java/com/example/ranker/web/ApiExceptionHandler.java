package com.example.ranker.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.example.ranker.domain.InvalidProfileException;
import com.example.ranker.domain.InvalidQueryException;
import com.example.ranker.domain.PaperNotFoundException;
import com.example.ranker.domain.PaperQuery;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Turns every failure into an HTTP status and an ApiError body {code, message} (spec section 7),
 * including the request errors Spring detects itself. Nothing internal reaches the client.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    static final String UNREADABLE_PROFILE =
            "The body must be a JSON object with a keywords object, such as {\"keywords\": {\"genomics\": 3}}";

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(InvalidProfileException.class)
    public ResponseEntity<ApiError> invalidProfile(InvalidProfileException e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_PROFILE", e.getMessage());
    }

    /**
     * The profile is the API's only request body, so a body that cannot be read is INVALID_PROFILE.
     * When the profile's own rules rejected it while it was read, their message is kept.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadableProfile(HttpMessageNotReadableException e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof InvalidProfileException invalid) {
                return invalidProfile(invalid);
            }
        }
        return error(HttpStatus.BAD_REQUEST, "INVALID_PROFILE", UNREADABLE_PROFILE);
    }

    @ExceptionHandler(InvalidQueryException.class)
    public ResponseEntity<ApiError> invalidQuery(InvalidQueryException e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_QUERY", e.getMessage());
    }

    /** A listing filter that is not a number at all. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> queryNotANumber(MethodArgumentTypeMismatchException e) {
        String rule = switch (e.getName()) {
            case PaperController.MIN_SCORE -> "must be a number from 0 to 1";
            case PaperController.LIMIT -> "must be a whole number from 1 to " + PaperQuery.MAX_LIMIT;
            default -> "has an invalid value";
        };
        return error(HttpStatus.BAD_REQUEST, "INVALID_QUERY",
                e.getName() + " " + rule + ", but was '" + e.getValue() + "'");
    }

    @ExceptionHandler(PaperNotFoundException.class)
    public ResponseEntity<ApiError> paperNotFound(PaperNotFoundException e) {
        return error(HttpStatus.NOT_FOUND, "PAPER_NOT_FOUND", e.getMessage());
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
