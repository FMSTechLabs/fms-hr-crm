package com.fms.hr_crm.tenant.exception;

import com.fms.hr_crm.tenant.voice.exception.VoiceCallConflictException;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.exception.WebhookRejectedException;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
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

/** Handles errors from this module's controllers only; each module has its own handler. */
@RestControllerAdvice(basePackages = "com.fms.hr_crm.tenant")
@Slf4j
@lombok.RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final com.fms.hr_crm.common.observability.ErrorReporter errorReporter;


    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(ResourceNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(com.fms.hr_crm.tenant.billing.PlanLimitException.class)
    public ResponseEntity<Map<String, Object>> handlePlanLimit(com.fms.hr_crm.tenant.billing.PlanLimitException ex) {
        return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(Map.of(
                "status", HttpStatus.PAYMENT_REQUIRED.value(),
                "error", "PLAN_LIMIT",
                "message", ex.getMessage(),
                "timestamp", LocalDateTime.now().toString()));
    }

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

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleTooLarge(Exception ex) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "The file is too large");
    }

    @ExceptionHandler({org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Map<String, Object>> handleBadPart(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, "A required value is missing or not valid");
    }

    @ExceptionHandler(com.fms.hr_crm.tenant.documents.storage.StorageException.class)
    public ResponseEntity<Map<String, Object>> handleStorage(Exception ex) {
        log.error("File storage failed: {}", ex.getMessage());
        return error(HttpStatus.SERVICE_UNAVAILABLE, "File storage is not available right now. Please try again.");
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

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception ex) {
        log.error("Unhandled exception", ex);
        errorReporter.report(ex, "tenant");
        String requestId = com.fms.hr_crm.common.observability.RequestId.current();
        return error(HttpStatus.INTERNAL_SERVER_ERROR, requestId == null ? "An unexpected error occurred"
                : "An unexpected error occurred (reference " + requestId + ")");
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
