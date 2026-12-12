package com.fms.hr_crm.tenant.exception;

import com.fms.hr_crm.tenant.voice.exception.VoiceCallConflictException;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.exception.WebhookRejectedException;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleBadRequest(IllegalArgumentException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(IllegalStateException ex) {
        return error(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        var msg = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return error(HttpStatus.BAD_REQUEST, msg);
    }

    @ExceptionHandler(VoiceResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(VoiceResourceNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(VoiceCallConflictException.class)
    public ResponseEntity<Map<String, Object>> handleVoiceConflict(VoiceCallConflictException ex) {
        return error(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(WebhookRejectedException.class)
    public ResponseEntity<Map<String, Object>> handleWebhookRejected(WebhookRejectedException ex) {
        log.warn("Voice webhook rejected: {}", ex.getMessage());
        return error(HttpStatus.UNAUTHORIZED, "Webhook rejected");
    }

    /** Without this, method-security denials would fall through to the generic 500 handler. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return error(HttpStatus.FORBIDDEN, "You do not have permission to perform this action");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        return error(HttpStatus.BAD_REQUEST, "Malformed request body");
    }

    @ExceptionHandler(ProviderException.class)
    public ResponseEntity<Map<String, Object>> handleProvider(ProviderException ex) {
        log.warn("Voice provider error: provider={}, kind={}", ex.getProvider(), ex.getKind());
        var status = switch (ex.getKind()) {
            case INTEGRATION_PENDING, CALLING_BLOCKED -> HttpStatus.CONFLICT;
            case BAD_REQUEST, INVALID_NUMBER, NOT_SUPPORTED -> HttpStatus.BAD_REQUEST;
            case RATE_LIMITED, UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case AUTHENTICATION -> HttpStatus.BAD_GATEWAY;
            case TIMEOUT_UNCERTAIN -> HttpStatus.GATEWAY_TIMEOUT;
        };
        return error(status, ex.getMessage());
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<Map<String, Object>> handleFeign(FeignException ex) {
        log.error("Feign call failed: {} — {}", ex.status(), ex.getMessage());
        var status = ex.status() > 0 ? HttpStatus.valueOf(ex.status()) : HttpStatus.BAD_GATEWAY;
        return error(status, "Downstream service error: " + ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception ex) {
        log.error("Unhandled exception", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of(
                "status", status.value(),
                "error",  status.getReasonPhrase(),
                "message", message,
                "timestamp", LocalDateTime.now().toString()
        ));
    }
}
