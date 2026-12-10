package com.samahith.scanner.web;

import java.util.Map;

import com.samahith.scanner.scan.ScanExceptions;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Turns API errors into small JSON bodies with the right status codes. */
@RestControllerAdvice(assignableTypes = ScanApiController.class)
public class ApiErrorHandler {

    @ExceptionHandler(ScanExceptions.UnknownTargetException.class)
    ResponseEntity<Map<String, String>> unknownTarget(ScanExceptions.UnknownTargetException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<Map<String, String>> badRequest(Exception e) {
        return error(HttpStatus.BAD_REQUEST, "Request body must be JSON like {\"targetName\": \"demo\"}.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<Map<String, String>> unsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Send the request body as application/json.");
    }

    @ExceptionHandler(ScanExceptions.RateLimitedException.class)
    ResponseEntity<Map<String, String>> rateLimited(ScanExceptions.RateLimitedException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfterSeconds()))
                .body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(ScanExceptions.ScannerBusyException.class)
    ResponseEntity<Map<String, String>> busy(ScanExceptions.ScannerBusyException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "30")
                .body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler({ScanExceptions.ScanNotFoundException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Map<String, String>> notFound(Exception e) {
        return error(HttpStatus.NOT_FOUND, new ScanExceptions.ScanNotFoundException().getMessage());
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
