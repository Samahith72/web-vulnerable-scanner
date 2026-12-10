package com.samahith.scanner.web;

import com.samahith.scanner.scan.ScanExceptions;
import com.samahith.scanner.web.dto.ErrorDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Turns API errors into {@link ErrorDto} bodies with the right status codes. */
@RestControllerAdvice(assignableTypes = {ScanApiController.class, MetaApiController.class})
public class ApiErrorHandler {

    private static final long BUSY_RETRY_SECONDS = 30;

    @ExceptionHandler({ScanExceptions.UnknownTargetException.class, ScanExceptions.ProfileUnavailableException.class})
    ResponseEntity<ErrorDto> badScanRequest(RuntimeException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ErrorDto> badBody(Exception e) {
        return error(HttpStatus.BAD_REQUEST, "Request body must be JSON like {\"targetName\": \"demo\"}.");
    }

    @ExceptionHandler(ScanExceptions.InvalidParameterException.class)
    ResponseEntity<ErrorDto> badParameter(ScanExceptions.InvalidParameterException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ErrorDto> unsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Send the request body as application/json.");
    }

    @ExceptionHandler(ScanExceptions.RateLimitedException.class)
    ResponseEntity<ErrorDto> rateLimited(ScanExceptions.RateLimitedException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfterSeconds()))
                .body(new ErrorDto(e.getMessage(), e.retryAfterSeconds()));
    }

    @ExceptionHandler(ScanExceptions.ScannerBusyException.class)
    ResponseEntity<ErrorDto> busy(ScanExceptions.ScannerBusyException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(BUSY_RETRY_SECONDS))
                .body(new ErrorDto(e.getMessage(), BUSY_RETRY_SECONDS));
    }

    @ExceptionHandler(ScanExceptions.ScanNotFinishedException.class)
    ResponseEntity<ErrorDto> notFinished(ScanExceptions.ScanNotFinishedException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(ScanExceptions.FindingNotFoundException.class)
    ResponseEntity<ErrorDto> findingNotFound(ScanExceptions.FindingNotFoundException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({ScanExceptions.ScanNotFoundException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorDto> notFound(Exception e) {
        return error(HttpStatus.NOT_FOUND, new ScanExceptions.ScanNotFoundException().getMessage());
    }

    private static ResponseEntity<ErrorDto> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ErrorDto.of(message));
    }
}
