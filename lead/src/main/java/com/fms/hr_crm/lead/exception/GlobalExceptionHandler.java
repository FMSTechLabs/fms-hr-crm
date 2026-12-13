package com.fms.hr_crm.lead.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

/** Handles errors from this module's controllers only; each module has its own handler. */
@RestControllerAdvice(basePackages = "com.fms.hr_crm.lead")
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(LeadNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleNotFound(LeadNotFoundException ex) {
        log.warn("Lead not found: {}", ex.getMessage());
        return error("NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(DuplicateLeadException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleDuplicate(DuplicateLeadException ex) {
        log.warn("Duplicate lead detected: {}", ex.getMessage());
        return error("DUPLICATE_LEAD", ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorResponse handleBusinessRule(IllegalStateException ex) {
        log.warn("Business rule violation: {}", ex.getMessage());
        return error("BUSINESS_RULE_VIOLATION", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = ex.getBindingResult()
                .getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        FieldError::getDefaultMessage
                ));
        return new ErrorResponse("VALIDATION_ERROR",
                "Request validation failed", fieldErrors, Instant.now());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleBadRequest(IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return error("BAD_REQUEST", ex.getMessage());
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handleAccessDenied(org.springframework.security.access.AccessDeniedException ex) {
        return error("FORBIDDEN", "Access denied");
    }

    /**
     * Last resort, so clients never get a raw stack-trace 500. Spring MVC's own exceptions
     * (missing parameter, 404, wrong method…) keep their status code.
     */
    @ExceptionHandler(Exception.class)
    public org.springframework.http.ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        if (ex instanceof org.springframework.web.ErrorResponse springError) {
            log.debug("Request error: {}", ex.getMessage());
            return org.springframework.http.ResponseEntity.status(springError.getStatusCode())
                    .body(error("REQUEST_ERROR", ex.getMessage()));
        }
        log.error("Unhandled exception", ex);
        return org.springframework.http.ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(error("INTERNAL_ERROR", "An unexpected error occurred"));
    }

    private ErrorResponse error(String code, String message) {
        return new ErrorResponse(code, message, Map.of(), Instant.now());
    }

    public record ErrorResponse(
            String code,
            String message,
            Map<String, String> fieldErrors,
            Instant timestamp
    ) {}
}