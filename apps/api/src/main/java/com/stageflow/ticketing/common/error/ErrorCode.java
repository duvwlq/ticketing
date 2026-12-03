package com.stageflow.ticketing.common.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Request is invalid"),
    INVALID_HOST(HttpStatus.BAD_REQUEST, "Request host is invalid"),
    HTTPS_REQUIRED(HttpStatus.UPGRADE_REQUIRED, "HTTPS is required"),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Authentication is required"),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "Access is denied"),
    EVENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Event not found"),
    SCHEDULE_NOT_FOUND(HttpStatus.NOT_FOUND, "Schedule not found"),
    SEAT_NOT_FOUND(HttpStatus.NOT_FOUND, "Seat not found"),
    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Reservation not found"),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "User not found"),
    QUEUE_ENTRY_NOT_FOUND(HttpStatus.NOT_FOUND, "Queue entry not found"),
    QUEUE_TOKEN_MISSING(HttpStatus.UNAUTHORIZED, "Queue token is required"),
    QUEUE_TOKEN_INVALID(HttpStatus.FORBIDDEN, "Queue token is invalid"),
    QUEUE_ENTRY_NOT_ALLOWED(HttpStatus.FORBIDDEN, "Queue entry is not allowed yet"),
    QUEUE_TOKEN_SUBJECT_MISMATCH(HttpStatus.FORBIDDEN, "Queue token does not belong to the user"),
    QUEUE_EVENT_MISMATCH(HttpStatus.FORBIDDEN, "Queue token does not match the event"),
    DUPLICATE_ACTIVE_QUEUE_ENTRY(HttpStatus.CONFLICT, "An active queue entry already exists"),
    SEAT_NOT_RESERVABLE(HttpStatus.CONFLICT, "Seat is not reservable"),
    USER_PENDING_RESERVATION_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "User already has a pending reservation"),
    RESERVATION_NOT_CONFIRMABLE(HttpStatus.CONFLICT, "Reservation cannot be confirmed"),
    RESERVATION_NOT_CANCELABLE(HttpStatus.CONFLICT, "Reservation cannot be cancelled"),
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "Member not found"),
    MEMBER_NOT_ACTIVE(HttpStatus.FORBIDDEN, "Member is not active"),
    MEMBER_STATE_CONFLICT(HttpStatus.CONFLICT, "Member state transition is not allowed"),
    MEMBER_VERSION_CONFLICT(HttpStatus.CONFLICT, "Member version is stale"),
    MEMBER_IDENTITY_CONFLICT(HttpStatus.CONFLICT, "External identity is already provisioned"),
    MEMBER_EMAIL_CONFLICT(HttpStatus.CONFLICT, "Email is already provisioned"),
    VERIFICATION_TOKEN_INVALID(HttpStatus.BAD_REQUEST, "Verification token is invalid"),
    VERIFICATION_TOKEN_EXPIRED(HttpStatus.GONE, "Verification token has expired"),
    VERIFICATION_RESEND_TOO_SOON(HttpStatus.TOO_MANY_REQUESTS, "Verification resend is too soon"),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Request quota exceeded"),
    RATE_LIMIT_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Traffic protection is unavailable"),
    REAUTHENTICATION_REQUIRED(HttpStatus.FORBIDDEN, "Fresh authentication is required"),
    MEMBER_HAS_PENDING_RESERVATION(HttpStatus.CONFLICT, "Member has a pending reservation"),
    IDEMPOTENCY_KEY_INVALID(HttpStatus.BAD_REQUEST, "Idempotency key is invalid"),
    IDEMPOTENCY_KEY_CONFLICT(HttpStatus.CONFLICT, "Idempotency key is already bound"),
    PAYMENT_ALREADY_EXISTS(HttpStatus.CONFLICT, "Payment order already exists"),
    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Payment order not found"),
    PAYMENT_NOT_PAYABLE(HttpStatus.CONFLICT, "Payment cannot be initiated"),
    PAYMENT_NOT_CANCELLABLE(HttpStatus.CONFLICT, "Payment cannot be cancelled"),
    PAYMENT_NOT_RECONCILABLE(HttpStatus.CONFLICT, "Payment is not in manual review"),
    PAYMENT_PROVIDER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Payment provider is unavailable"),
    PAYMENT_TRANSIENT_CONFLICT(HttpStatus.SERVICE_UNAVAILABLE, "Payment transaction should be retried"),
    WEBHOOK_INVALID(HttpStatus.BAD_REQUEST, "Webhook request is invalid"),
    WEBHOOK_UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Webhook authentication failed"),
    WEBHOOK_EVENT_CONFLICT(HttpStatus.CONFLICT, "Webhook event conflicts with stored event");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String message() {
        return message;
    }
}
