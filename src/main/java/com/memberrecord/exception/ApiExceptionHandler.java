package com.memberrecord.exception;

import com.memberrecord.dto.ApiErrorResponse;
import com.memberrecord.logging.SafeErrorDescriber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/** Turns every failure into the same JSON shape, without leaking data or internals. */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiErrorResponse> expected(ApiException e) {
        log.info("request rejected code={}", e.code());
        return respond(e.status(), e.code(), e.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiErrorResponse> unreadable(HttpMessageNotReadableException e) {
        return respond(400, "INVALID_JSON", "The request body is missing or is not valid JSON.");
    }

    /** Names the fields that failed, and never the values that were sent. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiErrorResponse> invalidBody(MethodArgumentNotValidException e) {
        String fields = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField).distinct().sorted().collect(Collectors.joining(", "));
        return respond(400, "INVALID_REQUEST", "Missing or invalid: " + fields + ".");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiErrorResponse> wrongType(MethodArgumentTypeMismatchException e) {
        return respond(400, "INVALID_PARAMETER", "Parameter '" + e.getName() + "' has the wrong type.");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiErrorResponse> wrongMethod(HttpRequestMethodNotSupportedException e) {
        return respond(405, "METHOD_NOT_ALLOWED", "This path does not support that HTTP method.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiErrorResponse> wrongMediaType(HttpMediaTypeNotSupportedException e) {
        return respond(415, "UNSUPPORTED_MEDIA_TYPE", "Send the body as application/json.");
    }

    /** The database is down or busy. The caller can safely retry, because writes are idempotent. */
    @ExceptionHandler({DataAccessResourceFailureException.class, TransientDataAccessException.class,
            CannotCreateTransactionException.class})
    ResponseEntity<ApiErrorResponse> unavailable(Exception e) {
        log.error("dependency unavailable type={} at={}", SafeErrorDescriber.type(e), SafeErrorDescriber.location(e));
        return ResponseEntity.status(503).header("Retry-After", "5")
                .body(ApiErrorResponse.of("TEMPORARILY_UNAVAILABLE", "Please retry shortly."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiErrorResponse> unexpected(Exception e) {
        // Spring's remaining 4xx errors, such as an unknown path.
        if (e instanceof ErrorResponse known && known.getStatusCode().is4xxClientError()) {
            return respond(known.getStatusCode().value(), "REQUEST_NOT_SUPPORTED",
                    "This path or request is not supported.");
        }
        log.error("unexpected error type={} at={}", SafeErrorDescriber.type(e), SafeErrorDescriber.location(e));
        return respond(500, "INTERNAL_ERROR", "Something went wrong. Quote the request ID when reporting it.");
    }

    private static ResponseEntity<ApiErrorResponse> respond(int status, String code, String message) {
        return ResponseEntity.status(status).body(ApiErrorResponse.of(code, message));
    }
}
