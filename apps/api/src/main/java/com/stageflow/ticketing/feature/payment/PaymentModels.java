package com.stageflow.ticketing.feature.payment;

import java.time.Instant;

public final class PaymentModels {

    private PaymentModels() {
    }

    public enum OrderStatus {
        PROCESSING,
        PAYMENT_FAILED,
        PAID,
        CANCEL_PENDING,
        CANCELLED,
        COMPENSATION_REQUIRED,
        MANUAL_REVIEW
    }

    public enum AttemptStatus {
        REQUESTED,
        APPROVED,
        DECLINED,
        UNKNOWN,
        FAILED
    }

    public enum PaymentStatus {
        CAPTURED,
        REFUND_PENDING,
        REFUNDED,
        COMPENSATION_REQUIRED,
        MANUAL_REVIEW
    }

    public enum RefundStatus {
        REQUESTED,
        UNKNOWN,
        SUCCEEDED,
        FAILED,
        MANUAL_REVIEW
    }

    public enum ReconciliationKind {
        CHARGE,
        REFUND,
        COMPENSATION
    }

    public record PaymentOrder(
            long id,
            long reservationId,
            long userId,
            long seatId,
            long amount,
            String currency,
            OrderStatus status,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record PaymentAttempt(
            long id,
            long orderId,
            int attemptNumber,
            String providerRequestId,
            AttemptStatus status,
            String providerPaymentId,
            int reconciliationAttempts,
            Instant nextReconcileAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CapturedPayment(
            long id,
            long orderId,
            String providerPaymentId,
            long amount,
            String currency,
            PaymentStatus status,
            long refundedAmount,
            Instant capturedAt,
            Instant updatedAt
    ) {
    }

    public record PaymentRefund(
            long id,
            long paymentId,
            String providerRefundRequestId,
            String providerRefundId,
            long amount,
            RefundStatus status,
            int reconciliationAttempts,
            Instant nextReconcileAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record IdempotencyRecord(
            String keyHash,
            String requestHash,
            String operation,
            long resourceId,
            Instant createdAt,
            Instant expiresAt
    ) {
    }

    public record PaymentSnapshot(
            PaymentOrder order,
            PaymentAttempt attempt,
            CapturedPayment payment,
            PaymentRefund refund
    ) {
    }

    public record ReconciliationWork(
            long orderId,
            ReconciliationKind kind,
            int attempts,
            Instant nextAttemptAt
    ) {
    }
}
