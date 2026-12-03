package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.member.MemberEligibilityPolicy;
import com.stageflow.ticketing.feature.payment.PaymentModels.IdempotencyRecord;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.RefundStatus;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import com.stageflow.ticketing.feature.seat.Seat;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class PaymentCancellationService {

    private static final Duration IDEMPOTENCY_REPLAY_WINDOW = Duration.ofHours(24);

    private final PaymentRepository payments;
    private final ReservationRepository reservations;
    private final SeatRepository seats;
    private final MemberEligibilityPolicy eligibility;
    private final PaymentTransactionExecutor transactions;
    private final PaymentProvider provider;
    private final PaymentReferenceGenerator references;
    private final PaymentTelemetry telemetry;
    private final PaymentSettlementFaultInjector faultInjector;
    private final Clock clock;

    public PaymentCancellationService(
            PaymentRepository payments,
            ReservationRepository reservations,
            SeatRepository seats,
            MemberEligibilityPolicy eligibility,
            PaymentTransactionExecutor transactions,
            PaymentProvider provider,
            PaymentReferenceGenerator references,
            PaymentTelemetry telemetry,
            PaymentSettlementFaultInjector faultInjector,
            Clock clock
    ) {
        this.payments = payments;
        this.reservations = reservations;
        this.seats = seats;
        this.eligibility = eligibility;
        this.transactions = transactions;
        this.provider = provider;
        this.references = references;
        this.telemetry = telemetry;
        this.faultInjector = faultInjector;
        this.clock = clock;
    }

    public CancellationResult cancel(
            String rawIdempotencyKey,
            long orderId,
            long actorUserId
    ) {
        String keyHash = PaymentDigests.idempotencyKeyHash(rawIdempotencyKey);
        PreparedRefund prepared = transactions.execute(
                () -> prepare(keyHash, orderId, actorUserId));
        if (!prepared.callProvider()) {
            return new CancellationResult(prepared.snapshot(), true);
        }
        PaymentSnapshot snapshot = prepared.snapshot();
        PaymentProvider.RefundResult result = provider.refund(
                new PaymentProvider.RefundCommand(
                        snapshot.refund().providerRefundRequestId(),
                        snapshot.payment().providerPaymentId(),
                        snapshot.payment().amount(),
                        snapshot.payment().currency()
                )
        );
        telemetry.provider("REFUND", result.outcome());
        faultInjector.afterRefundBeforeLocalApply(result);
        PaymentSnapshot applied = transactions.execute(
                () -> applyRefundResult(orderId, result));
        return new CancellationResult(applied, false);
    }

    PaymentSnapshot reconcileRefund(long orderId) {
        PaymentSnapshot snapshot = payments.findByOrderId(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        if (snapshot.refund() == null) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_CANCELLABLE);
        }
        PaymentProvider.RefundResult result = provider.lookupRefund(
                snapshot.refund().providerRefundRequestId());
        telemetry.provider("REFUND_LOOKUP", result.outcome());
        return transactions.execute(() -> applyRefundResult(orderId, result));
    }

    PaymentSnapshot compensate(long orderId) {
        PreparedRefund prepared = transactions.execute(() -> prepareCompensation(orderId));
        if (!prepared.callProvider()) {
            return reconcileRefund(orderId);
        }
        PaymentSnapshot snapshot = prepared.snapshot();
        PaymentProvider.RefundResult result = provider.refund(
                new PaymentProvider.RefundCommand(
                        snapshot.refund().providerRefundRequestId(),
                        snapshot.payment().providerPaymentId(),
                        snapshot.payment().amount(),
                        snapshot.payment().currency()
                )
        );
        telemetry.provider("COMPENSATION_REFUND", result.outcome());
        faultInjector.afterRefundBeforeLocalApply(result);
        return transactions.execute(() -> applyRefundResult(orderId, result));
    }

    PaymentSnapshot applyVerifiedRefundResult(
            long orderId,
            PaymentProvider.RefundResult result
    ) {
        return transactions.execute(() -> applyRefundResult(orderId, result));
    }

    private PreparedRefund prepare(
            String keyHash,
            long orderId,
            long actorUserId
    ) {
        eligibility.requireReadable(actorUserId);
        PaymentSnapshot snapshot = payments.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        if (snapshot.order().userId() != actorUserId) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        String requestHash = PaymentDigests.sha256(
                "v1|CANCEL|" + actorUserId + "|" + orderId + "|"
                        + snapshot.order().amount() + "|" + snapshot.order().currency());
        IdempotencyRecord existing = payments.findIdempotencyForUpdate(
                keyHash).orElse(null);
        if (existing != null) {
            if (!existing.requestHash().equals(requestHash)
                    || !"CANCEL".equals(existing.operation())
                    || existing.resourceId() != orderId) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
            }
            return new PreparedRefund(snapshot, false);
        }
        if (snapshot.order().status() != OrderStatus.PAID
                || snapshot.payment() == null
                || snapshot.payment().status() != PaymentStatus.CAPTURED
                || snapshot.refund() != null) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_CANCELLABLE);
        }
        Reservation reservation = reservations.findByIdForUpdate(
                        snapshot.order().reservationId())
                .orElseThrow(() -> new IllegalStateException("Reservation disappeared"));
        Seat seat = seats.findByIdForUpdate(reservation.seatId())
                .orElseThrow(() -> new IllegalStateException("Seat disappeared"));
        if (reservation.status() != ReservationStatus.CONFIRMED
                || seat.status() != SeatStatus.SOLD) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_CANCELLABLE);
        }
        Instant now = Instant.now(clock);
        IdempotencyRecord idempotency = new IdempotencyRecord(
                keyHash,
                requestHash,
                "CANCEL",
                orderId,
                now,
                now.plus(IDEMPOTENCY_REPLAY_WINDOW)
        );
        return new PreparedRefund(
                payments.createRefund(
                        orderId,
                        references.refundRequest(),
                        idempotency,
                        now
                ),
                true
        );
    }

    private PreparedRefund prepareCompensation(long orderId) {
        PaymentSnapshot snapshot = payments.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        if (snapshot.refund() != null) {
            return new PreparedRefund(snapshot, false);
        }
        if (snapshot.order().status() != OrderStatus.COMPENSATION_REQUIRED
                || snapshot.payment() == null
                || snapshot.payment().status() != PaymentStatus.COMPENSATION_REQUIRED) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_CANCELLABLE);
        }
        Instant now = Instant.now(clock);
        String keyHash = PaymentDigests.sha256("system-compensation|" + orderId);
        IdempotencyRecord idempotency = new IdempotencyRecord(
                keyHash,
                PaymentDigests.sha256(
                        "v1|COMPENSATE|" + orderId + "|"
                                + snapshot.order().amount() + "|"
                                + snapshot.order().currency()),
                "CANCEL",
                orderId,
                now,
                now.plus(IDEMPOTENCY_REPLAY_WINDOW)
        );
        return new PreparedRefund(
                payments.createRefund(
                        orderId,
                        references.refundRequest(),
                        idempotency,
                        now
                ),
                true
        );
    }

    private PaymentSnapshot applyRefundResult(
            long orderId,
            PaymentProvider.RefundResult result
    ) {
        PaymentSnapshot snapshot = payments.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new IllegalStateException("Payment order disappeared"));
        if (snapshot.refund() == null) {
            throw new IllegalStateException("Refund disappeared");
        }
        if (snapshot.refund().status() == RefundStatus.SUCCEEDED) {
            return snapshot;
        }
        Instant now = Instant.now(clock);
        return switch (result.outcome()) {
            case APPROVED -> applyApprovedRefund(snapshot, result.providerRefundId(), now);
            case DECLINED -> payments.applyRefundResult(
                    orderId,
                    RefundStatus.FAILED,
                    null,
                    OrderStatus.CANCEL_PENDING,
                    PaymentStatus.REFUND_PENDING,
                    false,
                    now
            );
            case UNKNOWN -> payments.applyRefundResult(
                    orderId,
                    RefundStatus.UNKNOWN,
                    null,
                    OrderStatus.CANCEL_PENDING,
                    PaymentStatus.REFUND_PENDING,
                    false,
                    now
            );
        };
    }

    private PaymentSnapshot applyApprovedRefund(
            PaymentSnapshot snapshot,
            String providerRefundId,
            Instant now
    ) {
        if (providerRefundId == null || providerRefundId.isBlank()) {
            return payments.applyRefundResult(
                    snapshot.order().id(),
                    RefundStatus.UNKNOWN,
                    null,
                    OrderStatus.CANCEL_PENDING,
                    PaymentStatus.REFUND_PENDING,
                    false,
                    now
            );
        }
        Reservation reservation = reservations.findByIdForUpdate(
                        snapshot.order().reservationId())
                .orElseThrow(() -> new IllegalStateException("Reservation disappeared"));
        Seat seat = seats.findByIdForUpdate(reservation.seatId())
                .orElseThrow(() -> new IllegalStateException("Seat disappeared"));
        if (reservation.status() == ReservationStatus.CONFIRMED
                && seat.status() == SeatStatus.SOLD) {
            seats.changeStatus(seat.id(), SeatStatus.SOLD, SeatStatus.AVAILABLE)
                    .orElseThrow(() -> new IllegalStateException(
                            "Seat changed during refund settlement"));
            reservations.changeStatus(
                    reservation.id(),
                    ReservationStatus.CONFIRMED,
                    ReservationStatus.CANCELLED
            ).orElseThrow(() -> new IllegalStateException(
                    "Reservation changed during refund settlement"));
        } else if ((reservation.status() != ReservationStatus.CANCELLED
                && reservation.status() != ReservationStatus.EXPIRED)
                || seat.status() != SeatStatus.AVAILABLE) {
            throw new IllegalStateException("Refund inventory tuple is inconsistent");
        }
        return payments.applyRefundResult(
                snapshot.order().id(),
                RefundStatus.SUCCEEDED,
                providerRefundId,
                OrderStatus.CANCELLED,
                PaymentStatus.REFUNDED,
                true,
                now
        );
    }

    public record CancellationResult(PaymentSnapshot snapshot, boolean replayed) {
    }

    private record PreparedRefund(PaymentSnapshot snapshot, boolean callProvider) {
    }
}
