package com.evpnc.loyalty;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps loyalty API validation, missing-header, and idempotency-conflict errors to
 * RFC 9457 ProblemDetails responses.
 */
@RestControllerAdvice
public class LoyaltyExceptionHandler {

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException ex) {
        String code = "Idempotency-Key".equalsIgnoreCase(ex.getHeaderName())
                ? "missing_idempotency_key"
                : "missing_header";
        return problem(
                HttpStatus.BAD_REQUEST,
                "urn:evpnc:loyalty:missing-header",
                "Missing required request header",
                "Required header '" + ex.getHeaderName() + "' is missing",
                code);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .findFirst()
                .orElse("Request validation failed");
        return problem(
                HttpStatus.BAD_REQUEST,
                "urn:evpnc:loyalty:validation-error",
                "Validation failed",
                detail,
                "validation_error");
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .findFirst()
                .orElse("Request validation failed");
        return problem(
                HttpStatus.BAD_REQUEST,
                "urn:evpnc:loyalty:validation-error",
                "Validation failed",
                detail,
                "validation_error");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "urn:evpnc:loyalty:malformed-request",
                "Malformed request body",
                "Request body could not be parsed as valid JSON",
                "malformed_request");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "urn:evpnc:loyalty:invalid-argument",
                "Invalid request parameter",
                ex.getMessage(),
                "invalid_request");
    }

    @ExceptionHandler(LoyaltyLedgerService.IdempotencyConflictException.class)
    public ProblemDetail handleIdempotencyConflict(LoyaltyLedgerService.IdempotencyConflictException ex) {
        return problem(
                HttpStatus.CONFLICT,
                "urn:evpnc:loyalty:idempotency-conflict",
                "Idempotency key conflict",
                ex.getMessage(),
                "idempotency_conflict");
    }

    private ProblemDetail problem(HttpStatus status, String type, String title, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(type));
        problem.setTitle(title);
        problem.setProperty("code", code);
        return problem;
    }
}
