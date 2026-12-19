package com.fms.hr_crm.notification.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.Map;

/** Errors of the notification module's endpoints as JSON, never a raw 500. */
@RestControllerAdvice(basePackages = "com.fms.hr_crm.notification")
@Slf4j
@lombok.RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final com.fms.hr_crm.common.observability.ErrorReporter errorReporter;


    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> notFoundOrBad(IllegalArgumentException ex) {
        var status = ex.getMessage() != null && ex.getMessage().endsWith("not found") ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return error(status, ex.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, Object>> invalid(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, "Invalid request");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> unexpected(Exception ex) {
        log.error("Unexpected error in the notification module", ex);
        errorReporter.report(ex, "notification");
        String requestId = com.fms.hr_crm.common.observability.RequestId.current();
        return error(HttpStatus.INTERNAL_SERVER_ERROR, requestId == null ? "An unexpected error occurred"
                : "An unexpected error occurred (reference " + requestId + ")");
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("status", status.value(), "error", status.getReasonPhrase(),
                "message", message, "timestamp", LocalDateTime.now().toString()));
    }
}
