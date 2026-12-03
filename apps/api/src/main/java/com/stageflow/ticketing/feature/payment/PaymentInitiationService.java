package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.member.MemberEligibilityPolicy;
import com.stageflow.ticketing.feature.payment.PaymentModels.AttemptStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.IdempotencyRecord;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentAttempt;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentOrder;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentStatus;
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
public class PaymentInitiationService {

    private static final String CURRENCY = "KRW";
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

    public PaymentInitiationService(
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

    public InitiationResult initiate(
            String rawIdempotencyKey,
            long reservationId,
            long actorUserId
    ) {
        String keyHash = PaymentDigests.idempotencyKeyHash(rawIdempotencyKey);
        PreparedCharge prepared = transactions.execute(
                () -> prepare(keyHash, reservationId, actorUserId));
        if (!prepared.callProvider()) {
            return new InitiationResult(prepared.snapshot(), true);
        }

        PaymentSnapshot snapshot = prepared.snapshot();
        PaymentProvider.ChargeResult result = provider.charge(
                new PaymentProvider.ChargeCommand(
                        snapshot.attempt().providerRequestId(),
                        "order-" + snapshot.order().id(),
                        snapshot.order().amount(),
                        snapshot.order().currency()
                )
        );
        telemetry.provider("CHARGE", result.outcome());
        faultInjector.afterChargeBeforeLocalApply(result);
        PaymentSnapshot applied = transactions.execute(
                () -> applyChargeResult(snapshot.order().id(), result));
        return new InitiationResult(applied, false);
    }

    public InitiationResult retry(
            String rawIdempotencyKey,
            long orderId,
            long actorUserId
    ) {
        String keyHash = PaymentDigests.idempotencyKeyHash(rawIdempotencyKey);
        PreparedCharge prepared = transactions.execute(
                () -> prepareRetry(keyHash, orderId, actorUserId));
        if (!prepared.callProvider()) {
            return new InitiationResult(prepared.snapshot(), true);
        }

        PaymentSnapshot snapshot = prepared.snapshot();
        PaymentProvider.ChargeResult result = provider.charge(
                new PaymentProvider.ChargeCommand(
                        snapshot.attempt().providerRequestId(),
                        "order-" + snapshot.order().id(),
                        snapshot.order().amount(),
                        snapshot.order().currency()
                )
        );
        telemetry.provider("RETRY_CHARGE", result.outcome());
        faultInjector.afterChargeBeforeLocalApply(result);
        PaymentSnapshot applied = transactions.execute(
                () -> applyChargeResult(snapshot.order().id(), result));
        return new InitiationResult(applied, false);
    }

    PaymentSnapshot reconcileCharge(long orderId) {
        PaymentSnapshot snapshot = payments.findByOrderId(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        PaymentProvider.ChargeResult result;
        if (snapshot.attempt().status() == AttemptStatus.REQUESTED) {
            result = provider.charge(new PaymentProvider.ChargeCommand(
                    snapshot.attempt().providerRequestId(),
                    "order-" + snapshot.order().id(),
                    snapshot.order().amount(),
                    snapshot.order().currency()
            ));
            telemetry.provider("RECOVERY_CHARGE", result.outcome());
        } else {
            result = provider.lookupCharge(snapshot.attempt().providerRequestId());
            telemetry.provider("CHARGE_LOOKUP", result.outcome());
        }
        return transactions.execute(() -> applyChargeResult(orderId, result));
    }

    PaymentSnapshot applyVerifiedChargeResult(
            long orderId,
            PaymentProvider.ChargeResult result
    ) {
        return transactions.execute(() -> applyChargeResult(orderId, result));
    }

    private PreparedCharge prepare(
            String keyHash,
            long reservationId,
            long actorUserId
    ) {
        eligibility.requireActiveForWrite(actorUserId);
        Reservation reservation = reservations.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new ApiException(ErrorCode.RESERVATION_NOT_FOUND));
        if (reservation.userId() != actorUserId) {
            throw new ApiException(ErrorCode.RESERVATION_NOT_FOUND);
        }
        Seat seat = seats.findByIdForUpdate(reservation.seatId())
                .orElseThrow(() -> new IllegalStateException("Reserved seat does not exist"));
        String requestHash = canonicalRequestHash(
                actorUserId, reservationId, seat.price(), CURRENCY);

        IdempotencyRecord existingKey = payments.findIdempotencyForUpdate(
                keyHash).orElse(null);
        if (existingKey != null) {
            if (!existingKey.requestHash().equals(requestHash)
                    || !"INITIATE".equals(existingKey.operation())) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
            }
            PaymentSnapshot existing = payments.findByOrderId(existingKey.resourceId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Idempotency resource disappeared"));
            return new PreparedCharge(existing, false);
        }
        if (payments.findByReservationId(reservationId).isPresent()) {
            throw new ApiException(ErrorCode.PAYMENT_ALREADY_EXISTS);
        }

        Instant now = Instant.now(clock);
        if (reservation.status() != ReservationStatus.PENDING
                || reservation.expiresAt().isBefore(now)
                || seat.status() != SeatStatus.HELD
                || seat.price() <= 0) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_PAYABLE);
        }
        PaymentOrder order = new PaymentOrder(
                0,
                reservation.id(),
                actorUserId,
                seat.id(),
                seat.price(),
                CURRENCY,
                OrderStatus.PROCESSING,
                now,
                now
        );
        PaymentAttempt attempt = new PaymentAttempt(
                0,
                0,
                1,
                references.chargeRequest(),
                AttemptStatus.REQUESTED,
                null,
                0,
                now.plusSeconds(30),
                now,
                now
        );
        IdempotencyRecord idempotency = new IdempotencyRecord(
                keyHash,
                requestHash,
                "INITIATE",
                0,
                now,
                now.plus(IDEMPOTENCY_REPLAY_WINDOW)
        );
        return new PreparedCharge(
                payments.createOrder(order, attempt, idempotency),
                true
        );
    }

    private PreparedCharge prepareRetry(
            String keyHash,
            long orderId,
            long actorUserId
    ) {
        eligibility.requireActiveForWrite(actorUserId);
        PaymentSnapshot snapshot = payments.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        if (snapshot.order().userId() != actorUserId) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        String requestHash = canonicalRetryRequestHash(snapshot.order());
        IdempotencyRecord existingKey = payments.findIdempotencyForUpdate(
                keyHash).orElse(null);
        if (existingKey != null) {
            if (!existingKey.requestHash().equals(requestHash)
                    || !"RETRY".equals(existingKey.operation())
                    || existingKey.resourceId() != orderId) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
            }
            return new PreparedCharge(snapshot, false);
        }

        Reservation reservation = reservations.findByIdForUpdate(
                        snapshot.order().reservationId())
                .orElseThrow(() -> new IllegalStateException("Reservation disappeared"));
        Seat seat = seats.findByIdForUpdate(snapshot.order().seatId())
                .orElseThrow(() -> new IllegalStateException("Reserved seat disappeared"));
        Instant now = Instant.now(clock);
        if (snapshot.order().status() != OrderStatus.PAYMENT_FAILED
                || snapshot.attempt().status() != AttemptStatus.DECLINED
                || reservation.status() != ReservationStatus.PENDING
                || reservation.expiresAt().isBefore(now)
                || seat.status() != SeatStatus.HELD) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_PAYABLE);
        }

        PaymentAttempt attempt = new PaymentAttempt(
                0,
                orderId,
                snapshot.attempt().attemptNumber() + 1,
                references.chargeRequest(),
                AttemptStatus.REQUESTED,
                null,
                0,
                now.plusSeconds(30),
                now,
                now
        );
        IdempotencyRecord idempotency = new IdempotencyRecord(
                keyHash,
                requestHash,
                "RETRY",
                orderId,
                now,
                now.plus(IDEMPOTENCY_REPLAY_WINDOW)
        );
        return new PreparedCharge(
                payments.createRetryAttempt(orderId, attempt, idempotency, now),
                true
        );
    }

    private PaymentSnapshot applyChargeResult(
            long orderId,
            PaymentProvider.ChargeResult providerResult
    ) {
        PaymentSnapshot snapshot = payments.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new IllegalStateException("Payment order disappeared"));
        if (snapshot.attempt().status() == AttemptStatus.APPROVED
                || (snapshot.attempt().status() == AttemptStatus.DECLINED
                && providerResult.outcome() != PaymentProvider.ProviderOutcome.APPROVED)) {
            return snapshot;
        }
        Instant now = Instant.now(clock);
        return switch (providerResult.outcome()) {
            case APPROVED -> applyApproval(snapshot, providerResult.providerPaymentId(), now);
            case DECLINED -> payments.applyChargeResult(
                    orderId,
                    snapshot.attempt().id(),
                    OrderStatus.PAYMENT_FAILED,
                    AttemptStatus.DECLINED,
                    null,
                    null,
                    now
            );
            case UNKNOWN -> payments.applyChargeResult(
                    orderId,
                    snapshot.attempt().id(),
                    OrderStatus.PROCESSING,
                    AttemptStatus.UNKNOWN,
                    null,
                    null,
                    now
            );
        };
    }

    private PaymentSnapshot applyApproval(
            PaymentSnapshot snapshot,
            String providerPaymentId,
            Instant now
    ) {
        if (providerPaymentId == null || providerPaymentId.isBlank()) {
            return payments.applyChargeResult(
                    snapshot.order().id(),
                    snapshot.attempt().id(),
                    OrderStatus.PROCESSING,
                    AttemptStatus.UNKNOWN,
                    null,
                    null,
                    now
            );
        }
        Reservation reservation = reservations.findByIdForUpdate(
                        snapshot.order().reservationId())
                .orElseThrow(() -> new IllegalStateException("Reservation disappeared"));
        Seat seat = seats.findByIdForUpdate(reservation.seatId())
                .orElseThrow(() -> new IllegalStateException("Reserved seat disappeared"));
        boolean payable = reservation.status() == ReservationStatus.PENDING
                && !reservation.expiresAt().isBefore(now)
                && seat.status() == SeatStatus.HELD;
        if (payable) {
            seats.changeStatus(seat.id(), SeatStatus.HELD, SeatStatus.SOLD)
                    .orElseThrow(() -> new IllegalStateException(
                            "Seat changed during payment settlement"));
            reservations.changeStatus(
                    reservation.id(),
                    ReservationStatus.PENDING,
                    ReservationStatus.CONFIRMED
            ).orElseThrow(() -> new IllegalStateException(
                    "Reservation changed during payment settlement"));
            return payments.applyChargeResult(
                    snapshot.order().id(),
                    snapshot.attempt().id(),
                    OrderStatus.PAID,
                    AttemptStatus.APPROVED,
                    providerPaymentId,
                    PaymentStatus.CAPTURED,
                    now
            );
        }

        if (reservation.status() == ReservationStatus.PENDING
                && reservation.expiresAt().isBefore(now)
                && seat.status() == SeatStatus.HELD) {
            seats.changeStatus(seat.id(), SeatStatus.HELD, SeatStatus.AVAILABLE)
                    .orElseThrow();
            reservations.changeStatus(
                    reservation.id(),
                    ReservationStatus.PENDING,
                    ReservationStatus.EXPIRED
            ).orElseThrow();
        }
        return payments.applyChargeResult(
                snapshot.order().id(),
                snapshot.attempt().id(),
                OrderStatus.COMPENSATION_REQUIRED,
                AttemptStatus.APPROVED,
                providerPaymentId,
                PaymentStatus.COMPENSATION_REQUIRED,
                now
        );
    }

    private String canonicalRequestHash(
            long actorUserId,
            long reservationId,
            long amount,
            String currency
    ) {
        return PaymentDigests.sha256(
                "v1|INITIATE|" + actorUserId + "|" + reservationId
                        + "|" + amount + "|" + currency);
    }

    private String canonicalRetryRequestHash(PaymentOrder order) {
        return PaymentDigests.sha256(
                "v1|RETRY|" + order.userId() + "|" + order.id()
                        + "|" + order.amount() + "|" + order.currency());
    }

    public record InitiationResult(PaymentSnapshot snapshot, boolean replayed) {
    }

    private record PreparedCharge(PaymentSnapshot snapshot, boolean callProvider) {
    }
}
