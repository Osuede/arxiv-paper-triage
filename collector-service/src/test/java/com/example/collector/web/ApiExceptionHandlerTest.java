package com.example.collector.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.example.collector.domain.CategoryNotFoundException;
import com.example.collector.domain.InvalidMaxException;
import com.example.collector.domain.PublishFailedException;
import com.example.collector.domain.RateLimitedException;
import com.example.collector.domain.UpstreamUnavailableException;

/** Calls each handler directly with the exception it handles. */
class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void anUnknownCategoryIs404CategoryNotFound() {
        ResponseEntity<ApiError> response = handler.categoryNotFound(new CategoryNotFoundException("xx.YY"));

        assertError(response, HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category 'xx.YY' is not supported");
    }

    @Test
    void aMaxOutOfRangeIs400InvalidMax() {
        ResponseEntity<ApiError> response =
                handler.invalidMax(new InvalidMaxException("max must be from 1 to 50, but was 0"));

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_MAX", "max must be from 1 to 50, but was 0");
    }

    @Test
    void aMaxThatIsNotANumberIs400InvalidMax() throws NoSuchMethodException {
        MethodParameter maxParameter =
                new MethodParameter(CollectController.class.getMethod("fetch", String.class, int.class), 1);

        ResponseEntity<ApiError> response = handler.maxNotANumber(
                new MethodArgumentTypeMismatchException("abc", int.class, "max", maxParameter, null));

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_MAX",
                "max must be a whole number from 1 to 50, but was 'abc'");
    }

    @Test
    void aRateLimitIs429WithRetryAfterInWholeSeconds() {
        ResponseEntity<ApiError> response = handler.rateLimited(new RateLimitedException(Duration.ofMillis(1200)));

        assertError(response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "arXiv may be called again in 2 s");
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("2");
    }

    @Test
    void anArxivFailureIs502UpstreamUnavailable() {
        ResponseEntity<ApiError> response = handler.upstreamUnavailable(
                new UpstreamUnavailableException("arXiv could not be reached", new IOException("connection reset")));

        assertError(response, HttpStatus.BAD_GATEWAY, "UPSTREAM_UNAVAILABLE", "arXiv could not be reached");
    }

    @Test
    void aPublishFailureIs503PublishFailed() {
        ResponseEntity<ApiError> response = handler.publishFailed(
                new PublishFailedException("Kafka did not acknowledge the event within 5 s"));

        assertError(response, HttpStatus.SERVICE_UNAVAILABLE, "PUBLISH_FAILED",
                "Kafka did not acknowledge the event within 5 s");
    }

    @Test
    void anUnknownUrlIs404EndpointNotFound() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/nope");

        ResponseEntity<ApiError> fromHandlerMapping = handler.endpointNotFound(
                new NoHandlerFoundException("POST", "/api/nope", new HttpHeaders()), request);
        ResponseEntity<ApiError> fromResourceHandler = handler.endpointNotFound(
                new NoResourceFoundException(HttpMethod.POST, "api/nope"), request);

        assertError(fromHandlerMapping, HttpStatus.NOT_FOUND, "ENDPOINT_NOT_FOUND", "No endpoint POST /api/nope");
        assertError(fromResourceHandler, HttpStatus.NOT_FOUND, "ENDPOINT_NOT_FOUND", "No endpoint POST /api/nope");
    }

    @Test
    void aWrongMethodIs405MethodNotAllowedWithAllow() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/categories/cs.LG/fetch");

        ResponseEntity<ApiError> response = handler.methodNotAllowed(
                new HttpRequestMethodNotSupportedException("GET", List.of("POST")), request);

        assertError(response, HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "Method GET is not allowed for /api/categories/cs.LG/fetch");
        assertThat(response.getHeaders().getAllow()).containsExactly(HttpMethod.POST);
    }

    @Test
    void aWrongContentTypeIs415UnsupportedMediaType() {
        ResponseEntity<ApiError> response = handler.unsupportedMediaType(
                new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON)));

        assertError(response, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "Content type 'text/plain' is not supported");
    }

    @Test
    void anotherRequestErrorSpringDetectsKeepsItsStatus() {
        ResponseEntity<ApiError> response =
                handler.unexpected(new MissingServletRequestParameterException("x", "String"));

        assertError(response, HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Bad Request");
    }

    @Test
    void anythingElseIs500InternalErrorWithoutDetails() {
        ResponseEntity<ApiError> response =
                handler.unexpected(new IllegalStateException("secret: connection string user=admin"));

        assertError(response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred");
    }

    private static void assertError(ResponseEntity<ApiError> response, HttpStatus status, String code, String message) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getBody()).isEqualTo(new ApiError(code, message));
    }
}
