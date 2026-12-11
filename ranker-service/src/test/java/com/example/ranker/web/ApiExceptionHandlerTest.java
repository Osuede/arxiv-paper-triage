package com.example.ranker.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.example.ranker.domain.InvalidProfileException;
import com.example.ranker.domain.InvalidQueryException;
import com.example.ranker.domain.PaperNotFoundException;

/** Calls each handler directly with the exception it handles. */
class ApiExceptionHandlerTest {

    private static final HttpInputMessage BODY = new MockHttpInputMessage(new byte[0]);

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void anInvalidProfileIs400InvalidProfile() {
        ResponseEntity<ApiError> response =
                handler.invalidProfile(new InvalidProfileException("A profile needs at least 1 keyword"));

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_PROFILE", "A profile needs at least 1 keyword");
    }

    @Test
    void anUnreadableBodyKeepsTheProfileRuleThatRejectedIt() {
        Exception jackson = new RuntimeException("Cannot construct instance",
                new InvalidProfileException("Keyword 'ai' appears more than once"));

        ResponseEntity<ApiError> response =
                handler.unreadableProfile(new HttpMessageNotReadableException("JSON parse error", jackson, BODY));

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_PROFILE", "Keyword 'ai' appears more than once");
    }

    @Test
    void anyOtherUnreadableBodyIs400InvalidProfileWithAnExample() {
        ResponseEntity<ApiError> response = handler.unreadableProfile(new HttpMessageNotReadableException(
                "JSON parse error", new IllegalStateException("Unexpected character"), BODY));

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_PROFILE",
                "The body must be a JSON object with a keywords object, such as {\"keywords\": {\"genomics\": 3}}");
    }

    @Test
    void anInvalidQueryIs400InvalidQuery() {
        ResponseEntity<ApiError> response =
                handler.invalidQuery(new InvalidQueryException("minScore must be from 0 to 1, but was 2.0"));

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_QUERY", "minScore must be from 0 to 1, but was 2.0");
    }

    @Test
    void aFilterThatIsNotANumberIs400InvalidQuery() throws NoSuchMethodException {
        assertError(handler.queryNotANumber(mismatch("minScore", 1, "high")), HttpStatus.BAD_REQUEST,
                "INVALID_QUERY", "minScore must be a number from 0 to 1, but was 'high'");
        assertError(handler.queryNotANumber(mismatch("limit", 2, "ten")), HttpStatus.BAD_REQUEST,
                "INVALID_QUERY", "limit must be a whole number from 1 to 100, but was 'ten'");
        assertError(handler.queryNotANumber(mismatch("other", 2, "x")), HttpStatus.BAD_REQUEST,
                "INVALID_QUERY", "other has an invalid value, but was 'x'");
    }

    @Test
    void anUnknownPaperIs404PaperNotFound() {
        ResponseEntity<ApiError> response = handler.paperNotFound(new PaperNotFoundException("nope"));

        assertError(response, HttpStatus.NOT_FOUND, "PAPER_NOT_FOUND", "No paper with id 'nope' is stored");
    }

    @Test
    void anUnknownUrlIs404EndpointNotFound() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/nope");

        ResponseEntity<ApiError> fromHandlerMapping = handler.endpointNotFound(
                new NoHandlerFoundException("GET", "/api/nope", new HttpHeaders()), request);
        ResponseEntity<ApiError> fromResourceHandler = handler.endpointNotFound(
                new NoResourceFoundException(HttpMethod.GET, "api/nope"), request);

        assertError(fromHandlerMapping, HttpStatus.NOT_FOUND, "ENDPOINT_NOT_FOUND", "No endpoint GET /api/nope");
        assertError(fromResourceHandler, HttpStatus.NOT_FOUND, "ENDPOINT_NOT_FOUND", "No endpoint GET /api/nope");
    }

    @Test
    void aWrongMethodIs405MethodNotAllowedWithAllow() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/profile");

        ResponseEntity<ApiError> response = handler.methodNotAllowed(
                new HttpRequestMethodNotSupportedException("POST", List.of("GET", "PUT")), request);

        assertError(response, HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "Method POST is not allowed for /api/profile");
        assertThat(response.getHeaders().getAllow()).containsExactlyInAnyOrder(HttpMethod.GET, HttpMethod.PUT);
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

    private static MethodArgumentTypeMismatchException mismatch(String name, int index, String value)
            throws NoSuchMethodException {
        MethodParameter parameter = new MethodParameter(
                PaperController.class.getMethod("list", String.class, double.class, int.class), index);
        return new MethodArgumentTypeMismatchException(value, double.class, name, parameter, null);
    }

    private static void assertError(ResponseEntity<ApiError> response, HttpStatus status, String code, String message) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getBody()).isEqualTo(new ApiError(code, message));
    }
}
