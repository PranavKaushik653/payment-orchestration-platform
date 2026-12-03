package com.payments.system.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

public final class PaymentExceptions {

    @Getter
    public static class ApiException extends RuntimeException {
        private final HttpStatus status;
        private final String error;
        public ApiException(HttpStatus status, String error, String message) {
            super(message);
            this.status = status;
            this.error = error;
        }
    }

    public static class InvalidRequestException extends ApiException {
        public InvalidRequestException(String message) { super(HttpStatus.BAD_REQUEST, "Bad Request", message); }
    }

    public static class MethodNotAllowedException extends ApiException {
        public MethodNotAllowedException(String message) { super(HttpStatus.UNPROCESSABLE_ENTITY, "Payment Method Not Allowed", message); }
    }

    public static class ConflictException extends ApiException {
        public ConflictException(String message) { super(HttpStatus.CONFLICT, "Conflict", message); }
    }

    public static class ForbiddenException extends ApiException {
        public ForbiddenException(String message) { super(HttpStatus.FORBIDDEN, "Forbidden", message); }
    }

    public static class UnauthorizedException extends ApiException {
        public UnauthorizedException(String message) { super(HttpStatus.UNAUTHORIZED, "Unauthorized", message); }
    }

    public static class TooManyRequestsException extends ApiException {
        public TooManyRequestsException(String message) { super(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", message); }
    }

    public static class RefundNotAllowedException extends ApiException {
        public RefundNotAllowedException(String message) { super(HttpStatus.UNPROCESSABLE_ENTITY, "Refund Not Allowed", message); }
    }

    public static class NotFoundException extends ApiException {
        public NotFoundException(String message) { super(HttpStatus.NOT_FOUND, "Not Found", message); }
    }

    public static class IdempotencyConflictException extends ApiException {
        public IdempotencyConflictException(String message) { super(HttpStatus.CONFLICT, "Conflict", message); }
    }

    // ── retained from the original code ──
    public static class DuplicateIdempotencyKeyException extends RuntimeException {
        public DuplicateIdempotencyKeyException(String key) {
            super("Payment with idempotency key '" + key + "' already processed.");
        }
    }

    public static class PaymentNotFoundException extends RuntimeException {
        public PaymentNotFoundException(String paymentId) { super("Payment not found: " + paymentId); }
    }

    public static class AllProvidersFailedException extends RuntimeException {
        public AllProvidersFailedException() { super("All payment providers failed. Please retry later."); }
    }

    /** Thrown by PSP adapters for timeouts / 503s. Triggers Resilience4j retry, CB and failover. */
    @Getter
    public static class ProviderUnavailableException extends RuntimeException {
        private final String provider;
        private final String errorCode;
        public ProviderUnavailableException(String provider, String errorCode, String reason) {
            super("Provider " + provider + " unavailable [" + errorCode + "]: " + reason);
            this.provider = provider;
            this.errorCode = errorCode;
        }
    }

    private PaymentExceptions() {}
}