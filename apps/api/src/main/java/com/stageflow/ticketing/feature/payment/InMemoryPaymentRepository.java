package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.payment.PaymentModels.AttemptStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.CapturedPayment;
import com.stageflow.ticketing.feature.payment.PaymentModels.IdempotencyRecord;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentAttempt;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentOrder;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentRefund;
import com.stageflow.ticketing.feature.payment.PaymentModels.RefundStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationKind;
import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationWork;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("memory")
public class InMemoryPaymentRepository implements PaymentRepository {

    private final AtomicLong orderIds = new AtomicLong();
    private final AtomicLong attemptIds = new AtomicLong();
    private final AtomicLong paymentIds = new AtomicLong();
    private final Map<Long, PaymentOrder> orders = new HashMap<>();
    private final Map<Long, PaymentAttempt> attempts = new HashMap<>();
    private final Map<Long, CapturedPayment> capturedPayments = new HashMap<>();
    private final Map<Long, PaymentRefund> refunds = new HashMap<>();
    private final Map<String, IdempotencyRecord> idempotency = new HashMap<>();
    private final Map<Long, Instant> leases = new HashMap<>();
    private final List<String> operatorActions = new ArrayList<>();

    @Override
    public synchronized Optional<IdempotencyRecord> findIdempotency(String keyHash) {
        return Optional.ofNullable(idempotency.get(keyHash));
    }

    @Override
    public synchronized Optional<IdempotencyRecord> findIdempotencyForUpdate(
            String keyHash
    ) {
        return findIdempotency(keyHash);
    }

    @Override
    public synchronized Optional<PaymentSnapshot> findByOrderId(long orderId) {
        PaymentOrder order = orders.get(orderId);
        return order == null ? Optional.empty() : Optional.of(snapshot(order));
    }

    @Override
    public synchronized Optional<PaymentSnapshot> findByReservationId(long reservationId) {
        return orders.values().stream()
                .filter(order -> order.reservationId() == reservationId)
                .findFirst()
                .map(this::snapshot);
    }

    @Override
    public synchronized Optional<PaymentSnapshot> findByOrderIdForUpdate(long orderId) {
        return findByOrderId(orderId);
    }

    @Override
    public synchronized PaymentSnapshot createOrder(
            PaymentOrder requestedOrder,
            PaymentAttempt requestedAttempt,
            IdempotencyRecord requestedIdempotency
    ) {
        if (idempotency.containsKey(requestedIdempotency.keyHash())) {
            throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
        }
        if (orders.values().stream().anyMatch(order ->
                order.reservationId() == requestedOrder.reservationId())) {
            throw new ApiException(ErrorCode.PAYMENT_ALREADY_EXISTS);
        }
        long orderId = orderIds.incrementAndGet();
        PaymentOrder order = new PaymentOrder(
                orderId,
                requestedOrder.reservationId(),
                requestedOrder.userId(),
                requestedOrder.seatId(),
                requestedOrder.amount(),
                requestedOrder.currency(),
                requestedOrder.status(),
                requestedOrder.createdAt(),
                requestedOrder.updatedAt()
        );
        long attemptId = attemptIds.incrementAndGet();
        PaymentAttempt attempt = new PaymentAttempt(
                attemptId,
                orderId,
                requestedAttempt.attemptNumber(),
                requestedAttempt.providerRequestId(),
                requestedAttempt.status(),
                null,
                0,
                requestedAttempt.nextReconcileAt(),
                requestedAttempt.createdAt(),
                requestedAttempt.updatedAt()
        );
        orders.put(orderId, order);
        attempts.put(orderId, attempt);
        idempotency.put(
                requestedIdempotency.keyHash(),
                new IdempotencyRecord(
                        requestedIdempotency.keyHash(),
                        requestedIdempotency.requestHash(),
                        requestedIdempotency.operation(),
                        orderId,
                        requestedIdempotency.createdAt(),
                        requestedIdempotency.expiresAt()
                )
        );
        return snapshot(order);
    }

    @Override
    public synchronized PaymentSnapshot createRetryAttempt(
            long orderId,
            PaymentAttempt requestedAttempt,
            IdempotencyRecord requestedIdempotency,
            Instant updatedAt
    ) {
        PaymentOrder order = orders.get(orderId);
        if (order == null) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        if (idempotency.containsKey(requestedIdempotency.keyHash())) {
            throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
        }
        PaymentAttempt attempt = new PaymentAttempt(
                attemptIds.incrementAndGet(),
                orderId,
                requestedAttempt.attemptNumber(),
                requestedAttempt.providerRequestId(),
                requestedAttempt.status(),
                null,
                0,
                requestedAttempt.nextReconcileAt(),
                requestedAttempt.createdAt(),
                requestedAttempt.updatedAt()
        );
        PaymentOrder changedOrder = new PaymentOrder(
                order.id(),
                order.reservationId(),
                order.userId(),
                order.seatId(),
                order.amount(),
                order.currency(),
                OrderStatus.PROCESSING,
                order.createdAt(),
                updatedAt
        );
        attempts.put(orderId, attempt);
        orders.put(orderId, changedOrder);
        idempotency.put(
                requestedIdempotency.keyHash(),
                new IdempotencyRecord(
                        requestedIdempotency.keyHash(),
                        requestedIdempotency.requestHash(),
                        requestedIdempotency.operation(),
                        orderId,
                        requestedIdempotency.createdAt(),
                        requestedIdempotency.expiresAt()
                )
        );
        return snapshot(changedOrder);
    }

    @Override
    public synchronized PaymentSnapshot applyChargeResult(
            long orderId,
            long attemptId,
            OrderStatus orderStatus,
            AttemptStatus attemptStatus,
            String providerPaymentId,
            PaymentStatus paymentStatus,
            Instant updatedAt
    ) {
        PaymentOrder currentOrder = orders.get(orderId);
        PaymentAttempt currentAttempt = attempts.get(orderId);
        if (currentOrder == null || currentAttempt == null || currentAttempt.id() != attemptId) {
            throw new IllegalStateException("Payment order or attempt disappeared");
        }
        PaymentOrder changedOrder = new PaymentOrder(
                currentOrder.id(),
                currentOrder.reservationId(),
                currentOrder.userId(),
                currentOrder.seatId(),
                currentOrder.amount(),
                currentOrder.currency(),
                orderStatus,
                currentOrder.createdAt(),
                updatedAt
        );
        PaymentAttempt changedAttempt = new PaymentAttempt(
                currentAttempt.id(),
                currentAttempt.orderId(),
                currentAttempt.attemptNumber(),
                currentAttempt.providerRequestId(),
                attemptStatus,
                providerPaymentId,
                currentAttempt.reconciliationAttempts(),
                attemptStatus == AttemptStatus.UNKNOWN
                        ? updatedAt.plusSeconds(30)
                        : null,
                currentAttempt.createdAt(),
                updatedAt
        );
        orders.put(orderId, changedOrder);
        attempts.put(orderId, changedAttempt);
        if (paymentStatus != null && providerPaymentId != null) {
            capturedPayments.computeIfAbsent(orderId, ignored -> new CapturedPayment(
                    paymentIds.incrementAndGet(),
                    orderId,
                    providerPaymentId,
                    currentOrder.amount(),
                    currentOrder.currency(),
                    paymentStatus,
                    0,
                    updatedAt,
                    updatedAt
            ));
        }
        return snapshot(changedOrder);
    }

    @Override
    public synchronized boolean blocksExpiration(long reservationId) {
        return findByReservationId(reservationId)
                .map(PaymentSnapshot::order)
                .map(PaymentOrder::status)
                .map(status -> status != OrderStatus.PAYMENT_FAILED)
                .orElse(false);
    }

    @Override
    public synchronized List<ReconciliationWork> listReconciliationWork(
            Instant now,
            int limit
    ) {
        List<ReconciliationWork> work = new ArrayList<>();
        for (PaymentOrder order : orders.values()) {
            PaymentAttempt attempt = attempts.get(order.id());
            PaymentRefund refund = refunds.get(order.id());
            ReconciliationWork candidate = candidate(order, attempt, refund, now);
            if (candidate != null) {
                work.add(candidate);
            }
        }
        return work.stream()
                .sorted(Comparator.comparingLong(ReconciliationWork::orderId))
                .limit(limit)
                .toList();
    }

    @Override
    public synchronized List<ReconciliationWork> claimReconciliationWork(
            String leaseToken,
            Instant now,
            Instant leaseUntil,
            int limit
    ) {
        List<ReconciliationWork> claimed = new ArrayList<>();
        for (ReconciliationWork work : listReconciliationWork(now, limit * 2)) {
            Instant currentLease = leases.get(work.orderId());
            if (currentLease != null && currentLease.isAfter(now)) {
                continue;
            }
            leases.put(work.orderId(), leaseUntil);
            if (work.kind() == ReconciliationKind.REFUND) {
                PaymentRefund refund = refunds.get(work.orderId());
                refunds.put(work.orderId(), new PaymentRefund(
                        refund.id(), refund.paymentId(), refund.providerRefundRequestId(),
                        refund.providerRefundId(), refund.amount(), refund.status(),
                        Math.min(5, refund.reconciliationAttempts() + 1),
                        refund.nextReconcileAt(), refund.createdAt(), refund.updatedAt()
                ));
            } else {
                PaymentAttempt attempt = attempts.get(work.orderId());
                attempts.put(work.orderId(), new PaymentAttempt(
                        attempt.id(), attempt.orderId(), attempt.attemptNumber(),
                        attempt.providerRequestId(), attempt.status(),
                        attempt.providerPaymentId(),
                        Math.min(5, attempt.reconciliationAttempts() + 1),
                        attempt.nextReconcileAt(), attempt.createdAt(), attempt.updatedAt()
                ));
            }
            claimed.add(new ReconciliationWork(
                    work.orderId(), work.kind(), Math.min(5, work.attempts() + 1),
                    work.nextAttemptAt()));
            if (claimed.size() == limit) {
                break;
            }
        }
        return claimed;
    }

    @Override
    public synchronized PaymentSnapshot markManualReview(
            long orderId,
            ReconciliationKind kind,
            Instant updatedAt
    ) {
        PaymentOrder order = orders.get(orderId);
        if (order == null) {
            throw new IllegalStateException("Payment order disappeared");
        }
        orders.put(orderId, new PaymentOrder(
                order.id(), order.reservationId(), order.userId(), order.seatId(),
                order.amount(), order.currency(), OrderStatus.MANUAL_REVIEW,
                order.createdAt(), updatedAt
        ));
        CapturedPayment payment = capturedPayments.get(orderId);
        if (payment != null) {
            capturedPayments.put(orderId, new CapturedPayment(
                    payment.id(), payment.orderId(), payment.providerPaymentId(),
                    payment.amount(), payment.currency(), PaymentStatus.MANUAL_REVIEW,
                    payment.refundedAmount(), payment.capturedAt(), updatedAt
            ));
        }
        PaymentRefund refund = refunds.get(orderId);
        if (refund != null) {
            refunds.put(orderId, new PaymentRefund(
                    refund.id(), refund.paymentId(), refund.providerRefundRequestId(),
                    refund.providerRefundId(), refund.amount(), RefundStatus.MANUAL_REVIEW,
                    refund.reconciliationAttempts(), null, refund.createdAt(), updatedAt
            ));
        }
        return snapshot(orders.get(orderId));
    }

    @Override
    public synchronized List<PaymentSnapshot> listManualReview(int limit) {
        return orders.values().stream()
                .filter(order -> order.status() == OrderStatus.MANUAL_REVIEW)
                .sorted(Comparator.comparingLong(PaymentOrder::id))
                .limit(limit)
                .map(this::snapshot)
                .toList();
    }

    @Override
    public synchronized PaymentSnapshot requeueManualReview(
            long orderId,
            String actor,
            String reason,
            Instant updatedAt
    ) {
        PaymentOrder order = orders.get(orderId);
        if (order == null) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        if (order.status() != OrderStatus.MANUAL_REVIEW) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_RECONCILABLE);
        }
        PaymentAttempt attempt = attempts.get(orderId);
        CapturedPayment payment = capturedPayments.get(orderId);
        PaymentRefund refund = refunds.get(orderId);
        OrderStatus targetOrder;
        if (refund != null) {
            targetOrder = OrderStatus.CANCEL_PENDING;
            refunds.put(orderId, new PaymentRefund(
                    refund.id(), refund.paymentId(), refund.providerRefundRequestId(),
                    refund.providerRefundId(), refund.amount(), RefundStatus.UNKNOWN,
                    0, updatedAt, refund.createdAt(), updatedAt
            ));
            capturedPayments.put(orderId, new CapturedPayment(
                    payment.id(), payment.orderId(), payment.providerPaymentId(),
                    payment.amount(), payment.currency(), PaymentStatus.REFUND_PENDING,
                    payment.refundedAmount(), payment.capturedAt(), updatedAt
            ));
        } else if (payment != null) {
            targetOrder = OrderStatus.COMPENSATION_REQUIRED;
            capturedPayments.put(orderId, new CapturedPayment(
                    payment.id(), payment.orderId(), payment.providerPaymentId(),
                    payment.amount(), payment.currency(),
                    PaymentStatus.COMPENSATION_REQUIRED,
                    payment.refundedAmount(), payment.capturedAt(), updatedAt
            ));
        } else {
            targetOrder = OrderStatus.PROCESSING;
        }
        attempts.put(orderId, new PaymentAttempt(
                attempt.id(), attempt.orderId(), attempt.attemptNumber(),
                attempt.providerRequestId(),
                payment == null ? AttemptStatus.UNKNOWN : attempt.status(),
                attempt.providerPaymentId(), 0, updatedAt,
                attempt.createdAt(), updatedAt
        ));
        orders.put(orderId, new PaymentOrder(
                order.id(), order.reservationId(), order.userId(), order.seatId(),
                order.amount(), order.currency(), targetOrder,
                order.createdAt(), updatedAt
        ));
        leases.remove(orderId);
        operatorActions.add(orderId + "|" + actor + "|" + reason);
        return snapshot(orders.get(orderId));
    }

    @Override
    public synchronized PaymentSnapshot createRefund(
            long orderId,
            String providerRefundRequestId,
            IdempotencyRecord requestedIdempotency,
            Instant createdAt
    ) {
        PaymentOrder order = orders.get(orderId);
        CapturedPayment payment = capturedPayments.get(orderId);
        if (order == null || payment == null || refunds.containsKey(orderId)) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_CANCELLABLE);
        }
        PaymentRefund refund = new PaymentRefund(
                paymentIds.incrementAndGet(),
                payment.id(),
                providerRefundRequestId,
                null,
                payment.amount(),
                RefundStatus.REQUESTED,
                0,
                createdAt.plusSeconds(30),
                createdAt,
                createdAt
        );
        refunds.put(orderId, refund);
        orders.put(orderId, new PaymentOrder(
                order.id(), order.reservationId(), order.userId(), order.seatId(),
                order.amount(), order.currency(), OrderStatus.CANCEL_PENDING,
                order.createdAt(), createdAt
        ));
        capturedPayments.put(orderId, new CapturedPayment(
                payment.id(), payment.orderId(), payment.providerPaymentId(),
                payment.amount(), payment.currency(), PaymentStatus.REFUND_PENDING,
                payment.refundedAmount(), payment.capturedAt(), createdAt
        ));
        idempotency.put(
                requestedIdempotency.keyHash(),
                new IdempotencyRecord(
                        requestedIdempotency.keyHash(),
                        requestedIdempotency.requestHash(),
                        requestedIdempotency.operation(),
                        orderId,
                        requestedIdempotency.createdAt(),
                        requestedIdempotency.expiresAt()
                )
        );
        return snapshot(orders.get(orderId));
    }

    @Override
    public synchronized PaymentSnapshot applyRefundResult(
            long orderId,
            RefundStatus refundStatus,
            String providerRefundId,
            OrderStatus orderStatus,
            PaymentStatus paymentStatus,
            boolean releaseInventory,
            Instant updatedAt
    ) {
        PaymentOrder order = orders.get(orderId);
        CapturedPayment payment = capturedPayments.get(orderId);
        PaymentRefund refund = refunds.get(orderId);
        if (order == null || payment == null || refund == null) {
            throw new IllegalStateException("Refund aggregate disappeared");
        }
        orders.put(orderId, new PaymentOrder(
                order.id(), order.reservationId(), order.userId(), order.seatId(),
                order.amount(), order.currency(), orderStatus,
                order.createdAt(), updatedAt
        ));
        capturedPayments.put(orderId, new CapturedPayment(
                payment.id(), payment.orderId(), payment.providerPaymentId(),
                payment.amount(), payment.currency(), paymentStatus,
                releaseInventory ? payment.amount() : payment.refundedAmount(),
                payment.capturedAt(), updatedAt
        ));
        refunds.put(orderId, new PaymentRefund(
                refund.id(), refund.paymentId(), refund.providerRefundRequestId(),
                providerRefundId, refund.amount(), refundStatus,
                refund.reconciliationAttempts(),
                refundStatus == RefundStatus.UNKNOWN || refundStatus == RefundStatus.FAILED
                        ? updatedAt.plusSeconds(30)
                        : null,
                refund.createdAt(), updatedAt
        ));
        leases.remove(orderId);
        return snapshot(orders.get(orderId));
    }

    private PaymentSnapshot snapshot(PaymentOrder order) {
        return new PaymentSnapshot(
                order,
                attempts.get(order.id()),
                capturedPayments.get(order.id()),
                refunds.get(order.id())
        );
    }

    private ReconciliationWork candidate(
            PaymentOrder order,
            PaymentAttempt attempt,
            PaymentRefund refund,
            Instant now
    ) {
        if (order.status() == OrderStatus.MANUAL_REVIEW
                || order.status() == OrderStatus.CANCELLED
                || order.status() == OrderStatus.PAID) {
            return null;
        }
        if (refund != null
                && (refund.status() == RefundStatus.REQUESTED
                || refund.status() == RefundStatus.UNKNOWN
                || refund.status() == RefundStatus.FAILED)
                && (refund.nextReconcileAt() == null
                || !refund.nextReconcileAt().isAfter(now))) {
            return new ReconciliationWork(
                    order.id(),
                    ReconciliationKind.REFUND,
                    refund.reconciliationAttempts(),
                    refund.nextReconcileAt()
            );
        }
        if (order.status() == OrderStatus.COMPENSATION_REQUIRED && refund == null) {
            return new ReconciliationWork(
                    order.id(),
                    ReconciliationKind.COMPENSATION,
                    attempt.reconciliationAttempts(),
                    attempt.nextReconcileAt()
            );
        }
        if ((attempt.status() == AttemptStatus.REQUESTED
                || attempt.status() == AttemptStatus.UNKNOWN)
                && (attempt.nextReconcileAt() == null
                || !attempt.nextReconcileAt().isAfter(now))) {
            return new ReconciliationWork(
                    order.id(),
                    ReconciliationKind.CHARGE,
                    attempt.reconciliationAttempts(),
                    attempt.nextReconcileAt()
            );
        }
        return null;
    }
}
