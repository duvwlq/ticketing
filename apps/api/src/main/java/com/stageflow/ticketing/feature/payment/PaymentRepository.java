package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.feature.payment.PaymentModels.AttemptStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.IdempotencyRecord;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentAttempt;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentOrder;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.RefundStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationWork;

public interface PaymentRepository {

    Optional<IdempotencyRecord> findIdempotency(String keyHash);

    Optional<IdempotencyRecord> findIdempotencyForUpdate(String keyHash);

    Optional<PaymentSnapshot> findByOrderId(long orderId);

    Optional<PaymentSnapshot> findByReservationId(long reservationId);

    Optional<PaymentSnapshot> findByOrderIdForUpdate(long orderId);

    PaymentSnapshot createOrder(
            PaymentOrder order,
            PaymentAttempt attempt,
            IdempotencyRecord idempotency
    );

    PaymentSnapshot createRetryAttempt(
            long orderId,
            PaymentAttempt attempt,
            IdempotencyRecord idempotency,
            Instant updatedAt
    );

    PaymentSnapshot applyChargeResult(
            long orderId,
            long attemptId,
            OrderStatus orderStatus,
            AttemptStatus attemptStatus,
            String providerPaymentId,
            PaymentStatus paymentStatus,
            Instant updatedAt
    );

    PaymentSnapshot createRefund(
            long orderId,
            String providerRefundRequestId,
            IdempotencyRecord idempotency,
            Instant createdAt
    );

    PaymentSnapshot applyRefundResult(
            long orderId,
            RefundStatus refundStatus,
            String providerRefundId,
            OrderStatus orderStatus,
            PaymentStatus paymentStatus,
            boolean releaseInventory,
            Instant updatedAt
    );

    List<ReconciliationWork> listReconciliationWork(Instant now, int limit);

    List<ReconciliationWork> claimReconciliationWork(
            String leaseToken,
            Instant now,
            Instant leaseUntil,
            int limit
    );

    PaymentSnapshot markManualReview(
            long orderId,
            PaymentModels.ReconciliationKind kind,
            Instant updatedAt
    );

    List<PaymentSnapshot> listManualReview(int limit);

    PaymentSnapshot requeueManualReview(
            long orderId,
            String actor,
            String reason,
            Instant updatedAt
    );

    boolean blocksExpiration(long reservationId);
}
