package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.ChargeScenario;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.RefundScenario;
import com.stageflow.ticketing.feature.payment.DeterministicPaymentSettlementFaultInjector;
import com.stageflow.ticketing.feature.payment.DeterministicPaymentSettlementFaultInjector.SimulatedPaymentProcessCrash;
import com.stageflow.ticketing.feature.payment.PaymentCancellationService;
import com.stageflow.ticketing.feature.payment.PaymentInitiationService;
import com.stageflow.ticketing.feature.payment.PaymentManualReviewService;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentStatus;
import com.stageflow.ticketing.feature.payment.PaymentReconciliationService;
import com.stageflow.ticketing.feature.payment.PaymentRepository;
import com.stageflow.ticketing.feature.payment.PaymentWebhookService;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import com.stageflow.ticketing.feature.reservation.ReservationTransitionService;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles({"memory", "demo", "identity-harness"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class PaymentRecoveryConcurrencyTest {

    @Autowired
    private PaymentInitiationService initiation;

    @Autowired
    private PaymentCancellationService cancellation;

    @Autowired
    private PaymentReconciliationService reconciliation;

    @Autowired
    private PaymentManualReviewService manualReview;

    @Autowired
    private PaymentWebhookService webhooks;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private ReservationTransitionService reservationTransitions;

    @Autowired
    private ReservationRepository reservations;

    @Autowired
    private SeatRepository seats;

    @Autowired
    private QueueEntryService queueEntries;

    @Autowired
    private QueueEntryRepository queueRepository;

    @Autowired
    private ReservationCreationService reservationCreation;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private DeterministicPaymentSettlementFaultInjector faultInjector;

    @BeforeEach
    void resetProvider() {
        provider.reset();
        faultInjector.reset();
    }

    @Test
    void crashAfterProviderChargeApprovalRecoversFromDurableIntent() {
        Reservation reservation = pendingReservation(11, 301);
        faultInjector.failAfterNextChargeApproval();

        assertThatThrownBy(() -> initiation.initiate(
                "crash-charge-init-0001", reservation.id(), 11))
                .isInstanceOf(SimulatedPaymentProcessCrash.class);
        var durable = payments.findByReservationId(reservation.id()).orElseThrow();
        assertThat(durable.order().status()).isEqualTo(OrderStatus.PROCESSING);
        assertThat(durable.attempt().status().name()).isEqualTo("REQUESTED");
        assertThat(durable.payment()).isNull();

        var recovered = reconciliation.runAt(Instant.now().plusSeconds(31), 10);
        assertThat(recovered.resolved()).isOne();
        var terminal = payments.findByOrderId(durable.order().id()).orElseThrow();
        assertThat(terminal.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(terminal.payment().status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(provider.chargeCalls()).isOne();
    }

    @Test
    void crashAfterProviderRefundApprovalRecoversWithoutSecondRefund() {
        Reservation reservation = pendingReservation(12, 302);
        long orderId = initiation.initiate(
                "crash-refund-init-0001", reservation.id(), 12).snapshot().order().id();
        faultInjector.failAfterNextRefundApproval();

        assertThatThrownBy(() -> cancellation.cancel(
                "crash-refund-cancel-0001", orderId, 12))
                .isInstanceOf(SimulatedPaymentProcessCrash.class);
        var durable = payments.findByOrderId(orderId).orElseThrow();
        assertThat(durable.order().status()).isEqualTo(OrderStatus.CANCEL_PENDING);
        assertThat(durable.refund().status().name()).isEqualTo("REQUESTED");

        var recovered = reconciliation.runAt(Instant.now().plusSeconds(31), 10);
        assertThat(recovered.resolved()).isOne();
        var terminal = payments.findByOrderId(orderId).orElseThrow();
        assertThat(terminal.order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(terminal.payment().status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(provider.refundCalls()).isOne();
    }

    @Test
    void providerTimeoutsStayRecoverableWithoutDuplicateChargeOrRefund() {
        provider.scriptNextCharge(ChargeScenario.TIMEOUT_BEFORE_EFFECT);
        Reservation chargeReservation = pendingReservation(11, 301);
        var unknownCharge = initiation.initiate(
                "timeout-charge-init-0001", chargeReservation.id(), 11);

        assertThat(unknownCharge.snapshot().order().status())
                .isEqualTo(OrderStatus.PROCESSING);
        assertThat(unknownCharge.snapshot().attempt().status().name())
                .isEqualTo("UNKNOWN");
        initiation.initiate("timeout-charge-init-0001", chargeReservation.id(), 11);
        assertThat(provider.chargeCalls()).isOne();

        var chargeRecovery = reconciliation.runAt(
                Instant.now().plusSeconds(31), 10);
        assertThat(chargeRecovery.pending()).isOne();
        assertThat(payments.findByOrderId(
                        unknownCharge.snapshot().order().id()).orElseThrow()
                .order().status()).isEqualTo(OrderStatus.PROCESSING);

        Reservation refundReservation = pendingReservation(12, 302);
        long refundOrderId = initiation.initiate(
                "timeout-refund-init-0001", refundReservation.id(), 12)
                .snapshot().order().id();
        provider.scriptNextRefund(RefundScenario.TIMEOUT_BEFORE_EFFECT);
        var unknownRefund = cancellation.cancel(
                "timeout-refund-cancel-001", refundOrderId, 12);

        assertThat(unknownRefund.snapshot().order().status())
                .isEqualTo(OrderStatus.CANCEL_PENDING);
        assertThat(unknownRefund.snapshot().payment().status())
                .isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(unknownRefund.snapshot().refund().status().name())
                .isEqualTo("UNKNOWN");
        cancellation.cancel("timeout-refund-cancel-001", refundOrderId, 12);
        assertThat(provider.refundCalls()).isOne();

        var refundRecovery = reconciliation.runAt(
                Instant.now().plusSeconds(31), 10);
        assertThat(refundRecovery.pending()).isGreaterThanOrEqualTo(1);
        var recoverable = payments.findByOrderId(refundOrderId).orElseThrow();
        assertThat(recoverable.order().status()).isEqualTo(OrderStatus.CANCEL_PENDING);
        assertThat(recoverable.payment().status()).isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(reservations.findById(refundReservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(seats.findById(refundReservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.SOLD);
    }

    @Test
    void declinedRefundKeepsInventorySoldAndExhaustsToManualReview() {
        Reservation reservation = pendingReservation(13, 303);
        long orderId = initiation.initiate(
                "declined-refund-init-01", reservation.id(), 13)
                .snapshot().order().id();
        provider.scriptNextRefund(RefundScenario.DECLINE);

        var declined = cancellation.cancel(
                "declined-refund-cancel-01", orderId, 13).snapshot();
        assertThat(declined.order().status()).isEqualTo(OrderStatus.CANCEL_PENDING);
        assertThat(declined.payment().status()).isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(declined.refund().status().name()).isEqualTo("FAILED");
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.SOLD);

        Instant runAt = Instant.now().plusSeconds(31);
        PaymentReconciliationService.ReconciliationResult result = null;
        for (int attempt = 1; attempt <= 5; attempt++) {
            result = reconciliation.runAt(runAt, 10);
            runAt = runAt.plusSeconds(31);
        }

        assertThat(result).isNotNull();
        assertThat(result.manualReview()).isOne();
        var stopped = payments.findByOrderId(orderId).orElseThrow();
        assertThat(stopped.order().status()).isEqualTo(OrderStatus.MANUAL_REVIEW);
        assertThat(stopped.payment().status()).isEqualTo(PaymentStatus.MANUAL_REVIEW);
        assertThat(stopped.refund().status().name()).isEqualTo("MANUAL_REVIEW");
        assertThat(provider.refundCalls()).isOne();
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.SOLD);

        provider.approvePendingRefund(stopped.refund().providerRefundRequestId());
        assertThatThrownBy(() -> manualReview.requeue(
                orderId, "operator", " a "))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).errorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        assertThat(payments.findByOrderId(orderId).orElseThrow().order().status())
                .isEqualTo(OrderStatus.MANUAL_REVIEW);

        var requeued = manualReview.requeue(
                orderId, "operator", "provider dashboard confirms refund");
        assertThat(requeued.order().status()).isEqualTo(OrderStatus.CANCEL_PENDING);
        assertThat(requeued.payment().status()).isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(requeued.refund().status().name()).isEqualTo("UNKNOWN");
        assertThat(requeued.refund().reconciliationAttempts()).isZero();

        var recovered = reconciliation.runAt(Instant.now().plusSeconds(1), 10);
        assertThat(recovered.resolved()).isOne();
        var terminal = payments.findByOrderId(orderId).orElseThrow();
        assertThat(terminal.order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(terminal.payment().status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(terminal.payment().refundedAmount())
                .isEqualTo(terminal.payment().amount());
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CANCELLED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.AVAILABLE);

    }

    @Test
    void cancellationRacingDelayedApprovalConvergesThroughCompensation() {
        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        Reservation reservation = pendingReservation(11, 301);
        var initiated = initiation.initiate(
                "race-payment-cancel-0001", reservation.id(), 11).snapshot();

        reservationTransitions.cancel(reservation.id(), 11);
        provider.approvePendingCharge(initiated.attempt().providerRequestId());

        Instant firstRun = Instant.now().plusSeconds(31);
        var settlement = reconciliation.runAt(firstRun, 10);
        assertThat(settlement.pending()).isOne();
        assertThat(payments.findByOrderId(initiated.order().id()).orElseThrow()
                .order().status()).isEqualTo(OrderStatus.COMPENSATION_REQUIRED);

        var compensation = reconciliation.runAt(firstRun.plusSeconds(31), 10);
        assertThat(compensation.resolved()).isOne();
        var terminal = payments.findByOrderId(initiated.order().id()).orElseThrow();
        assertThat(terminal.order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(terminal.payment().status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(terminal.payment().amount())
                .isEqualTo(terminal.payment().refundedAmount());
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CANCELLED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.AVAILABLE);
        assertThat(provider.chargeCalls()).isOne();
        assertThat(provider.refundCalls()).isOne();
    }

    @Test
    void concurrentSameKeyRefundCreatesOneLogicalRefund() throws Exception {
        Reservation reservation = pendingReservation(12, 302);
        long orderId = initiation.initiate(
                "race-refund-init-0001", reservation.id(), 12).snapshot().order().id();
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<OrderStatus>> calls = new ArrayList<>();
            for (int index = 0; index < 16; index++) {
                calls.add(() -> cancellation.cancel(
                                "race-refund-cancel-0001", orderId, 12)
                        .snapshot().order().status());
            }
            List<OrderStatus> outcomes = pool.invokeAll(calls).stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .toList();

            assertThat(outcomes).allMatch(status ->
                    status == OrderStatus.CANCEL_PENDING
                            || status == OrderStatus.CANCELLED);
        } finally {
            pool.shutdownNow();
        }

        var terminal = cancellation.cancel(
                "race-refund-cancel-0001", orderId, 12).snapshot();
        assertThat(terminal.order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(terminal.payment().refundedAmount())
                .isEqualTo(terminal.payment().amount());
        assertThat(provider.refundCalls()).isOne();
    }

    @Test
    void duplicateConcurrentWebhookHasOneLedgerWinnerAndOneSettlement() throws Exception {
        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        Reservation reservation = pendingReservation(13, 303);
        long orderId = initiation.initiate(
                "race-webhook-init-0001", reservation.id(), 13).snapshot().order().id();
        byte[] body = webhookBody(orderId, "provider-payment-race-0001");
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String signature = signature(timestamp, body);
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<PaymentWebhookService.WebhookResult>> calls =
                    new ArrayList<>();
            for (int index = 0; index < 16; index++) {
                calls.add(() -> webhooks.handle(
                        "event-race-payment-0001", timestamp, signature, body));
            }
            List<PaymentWebhookService.WebhookResult> results =
                    pool.invokeAll(calls).stream()
                            .map(future -> {
                                try {
                                    return future.get();
                                } catch (Exception exception) {
                                    throw new IllegalStateException(exception);
                                }
                            })
                            .toList();
            assertThat(results).filteredOn(result -> !result.replayed()).hasSize(1);
            assertThat(results).filteredOn(PaymentWebhookService.WebhookResult::replayed)
                    .hasSize(15);
        } finally {
            pool.shutdownNow();
        }

        var terminal = payments.findByOrderId(orderId).orElseThrow();
        assertThat(terminal.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(terminal.payment().status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.SOLD);

    }

    @Test
    void delayedWebhookForSupersededAttemptIsIgnoredWithoutRegressingRetry() {
        provider.scriptNextCharge(ChargeScenario.DECLINE);
        Reservation reservation = pendingReservation(11, 301);
        var declined = initiation.initiate(
                "reordered-decline-init-01", reservation.id(), 11).snapshot();
        String supersededRequestId = declined.attempt().providerRequestId();

        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        var retry = initiation.retry(
                "reordered-decline-retry-1", declined.order().id(), 11).snapshot();
        assertThat(retry.order().status()).isEqualTo(OrderStatus.PROCESSING);

        byte[] staleBody = paymentWebhookBody(
                "payment.declined",
                retry.order().id(),
                supersededRequestId,
                "provider-payment-unused");
        String staleTimestamp = Long.toString(Instant.now().getEpochSecond());
        var ignored = webhooks.handle(
                "event-superseded-decline-01",
                staleTimestamp,
                signature(staleTimestamp, staleBody),
                staleBody
        );

        assertThat(ignored.status().name()).isEqualTo("IGNORED");
        var unchanged = payments.findByOrderId(retry.order().id()).orElseThrow();
        assertThat(unchanged.order().status()).isEqualTo(OrderStatus.PROCESSING);
        assertThat(unchanged.attempt().status().name()).isEqualTo("UNKNOWN");
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.PENDING);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.HELD);

        byte[] currentBody = paymentWebhookBody(
                "payment.approved",
                retry.order().id(),
                retry.attempt().providerRequestId(),
                "provider-payment-current-01");
        String currentTimestamp = Long.toString(Instant.now().getEpochSecond());
        var applied = webhooks.handle(
                "event-current-approval-0001",
                currentTimestamp,
                signature(currentTimestamp, currentBody),
                currentBody
        );

        assertThat(applied.status().name()).isEqualTo("APPLIED");
        var terminal = payments.findByOrderId(retry.order().id()).orElseThrow();
        assertThat(terminal.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(terminal.payment().status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.SOLD);

        byte[] lateDeclineBody = paymentWebhookBody(
                "payment.declined",
                retry.order().id(),
                retry.attempt().providerRequestId(),
                "provider-payment-current-01");
        String lateTimestamp = Long.toString(Instant.now().getEpochSecond());
        webhooks.handle(
                "event-late-decline-current-1",
                lateTimestamp,
                signature(lateTimestamp, lateDeclineBody),
                lateDeclineBody
        );

        var monotonic = payments.findByOrderId(retry.order().id()).orElseThrow();
        assertThat(monotonic.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(monotonic.payment().status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.SOLD);
    }

    @Test
    void verifiedApprovalAfterDeclineWinsAndCannotBeRegressed() {
        provider.scriptNextCharge(ChargeScenario.DECLINE);
        Reservation reservation = pendingReservation(12, 302);
        var declined = initiation.initiate(
                "decline-then-approve-init-1", reservation.id(), 12).snapshot();
        assertThat(declined.order().status()).isEqualTo(OrderStatus.PAYMENT_FAILED);

        byte[] approval = paymentWebhookBody(
                "payment.approved",
                declined.order().id(),
                declined.attempt().providerRequestId(),
                "provider-payment-late-approval");
        String approvalTimestamp = Long.toString(Instant.now().getEpochSecond());
        webhooks.handle(
                "event-approval-after-decline",
                approvalTimestamp,
                signature(approvalTimestamp, approval),
                approval
        );

        var captured = payments.findByOrderId(declined.order().id()).orElseThrow();
        assertThat(captured.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(captured.attempt().status().name()).isEqualTo("APPROVED");
        assertThat(captured.payment().status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.SOLD);

        byte[] lateDecline = paymentWebhookBody(
                "payment.declined",
                captured.order().id(),
                captured.attempt().providerRequestId(),
                "provider-payment-late-approval");
        String declineTimestamp = Long.toString(Instant.now().getEpochSecond());
        webhooks.handle(
                "event-decline-after-approval",
                declineTimestamp,
                signature(declineTimestamp, lateDecline),
                lateDecline
        );

        var monotonic = payments.findByOrderId(captured.order().id()).orElseThrow();
        assertThat(monotonic.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(monotonic.attempt().status().name()).isEqualTo("APPROVED");
        assertThat(monotonic.payment().status()).isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void workerLeasePreventsDuplicateClaimAndExhaustionEndsInManualReview()
            throws Exception {
        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        Reservation reservation = pendingReservation(11, 304);
        long orderId = initiation.initiate(
                "race-worker-init-0001", reservation.id(), 11).snapshot().order().id();
        Instant runAt = Instant.now().plusSeconds(31);
        var pool = Executors.newFixedThreadPool(2);
        List<PaymentReconciliationService.ReconciliationResult> firstResults;
        try {
            Instant concurrentRunAt = runAt;
            List<Callable<PaymentReconciliationService.ReconciliationResult>> tasks =
                    List.of(
                            () -> reconciliation.runAt(concurrentRunAt, 10),
                            () -> reconciliation.runAt(concurrentRunAt, 10));
            firstResults = pool.invokeAll(tasks)
                    .stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .toList();
        } finally {
            pool.shutdownNow();
        }
        assertThat(firstResults.stream().mapToInt(
                PaymentReconciliationService.ReconciliationResult::claimed).sum())
                .isOne();

        PaymentReconciliationService.ReconciliationResult result = null;
        for (int attempt = 2; attempt <= 5; attempt++) {
            runAt = runAt.plusSeconds(31);
            result = reconciliation.runAt(runAt, 10);
        }
        assertThat(result).isNotNull();
        assertThat(result.manualReview()).isOne();
        assertThat(payments.findByOrderId(orderId).orElseThrow().order().status())
                .isEqualTo(OrderStatus.MANUAL_REVIEW);
        assertThat(provider.chargeCalls()).isOne();

        assertThat(manualReview.list(20)).extracting(snapshot ->
                snapshot.order().id()).containsExactly(orderId);
        String providerRequestId = payments.findByOrderId(orderId).orElseThrow()
                .attempt().providerRequestId();
        provider.approvePendingCharge(providerRequestId);
        manualReview.requeue(
                orderId, "operator", "provider dashboard confirms capture");
        var operatorRecovery = reconciliation.runAt(
                Instant.now().plusSeconds(1), 10);
        assertThat(operatorRecovery.resolved()).isOne();
        assertThat(payments.findByOrderId(orderId).orElseThrow().order().status())
                .isEqualTo(OrderStatus.PAID);
    }

    @Test
    void forgedAndStaleCallbacksDoNotChangePaymentReservationOrSeat() {
        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        Reservation reservation = pendingReservation(12, 305);
        var before = initiation.initiate(
                "race-forged-init-0001", reservation.id(), 12).snapshot();
        byte[] body = webhookBody(before.order().id(), "provider-payment-forged-01");
        String current = Long.toString(Instant.now().getEpochSecond());

        assertThatThrownBy(() -> webhooks.handle(
                "event-forged-payment-01", current, "v1=" + "0".repeat(64), body))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).errorCode())
                .isEqualTo(ErrorCode.WEBHOOK_UNAUTHENTICATED);
        String stale = Long.toString(Instant.now().minusSeconds(301).getEpochSecond());
        assertThatThrownBy(() -> webhooks.handle(
                "event-stale-payment-0001", stale, signature(stale, body), body))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).errorCode())
                .isEqualTo(ErrorCode.WEBHOOK_UNAUTHENTICATED);
        byte[] tamperedMoney = new String(body, StandardCharsets.UTF_8)
                .replace("\"amount\":120000", "\"amount\":1")
                .getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> webhooks.handle(
                "event-tampered-money-0001",
                current,
                signature(current, tamperedMoney),
                tamperedMoney))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).errorCode())
                .isEqualTo(ErrorCode.WEBHOOK_INVALID);

        var unchanged = payments.findByOrderId(before.order().id()).orElseThrow();
        assertThat(unchanged.order().status()).isEqualTo(OrderStatus.PROCESSING);
        assertThat(unchanged.payment()).isNull();
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.PENDING);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.HELD);
    }

    @Test
    void refundCallbackBeforeRefundIntentIsDeferredWithoutStateChange() {
        Reservation reservation = pendingReservation(13, 301);
        var captured = initiation.initiate(
                "race-reordered-init-0001", reservation.id(), 13).snapshot();
        byte[] body = refundWebhookBody(
                captured.order().id(), "provider-refund-reordered-01");
        String timestamp = Long.toString(Instant.now().getEpochSecond());

        var result = webhooks.handle(
                "event-refund-before-intent-01",
                timestamp,
                signature(timestamp, body),
                body
        );

        assertThat(result.status().name()).isEqualTo("DEFERRED");
        var unchanged = payments.findByOrderId(captured.order().id()).orElseThrow();
        assertThat(unchanged.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(unchanged.payment().status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(unchanged.refund()).isNull();
        assertThat(reservations.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(seats.findById(reservation.seatId()).orElseThrow().status())
                .isEqualTo(SeatStatus.SOLD);
    }

    private Reservation pendingReservation(long userId, long seatId) {
        QueueEntry waiting = queueEntries.enter(1, userId);
        QueueEntry allowed = queueRepository.changeStatus(
                waiting.token(), QueueEntryStatus.WAITING, QueueEntryStatus.ALLOWED)
                .orElseThrow();
        return reservationCreation.create(allowed.token(), userId, seatId);
    }

    private byte[] webhookBody(long orderId, String providerPaymentId) {
        String providerRequestId = payments.findByOrderId(orderId)
                .orElseThrow()
                .attempt()
                .providerRequestId();
        return paymentWebhookBody(
                "payment.approved",
                orderId,
                providerRequestId,
                providerPaymentId
        );
    }

    private byte[] paymentWebhookBody(
            String type,
            long orderId,
            String providerRequestId,
            String providerPaymentId
    ) {
        return ("""
                {
                  "type":"%s",
                  "merchantOrderReference":"order-%d",
                  "providerRequestId":"%s",
                  "providerPaymentId":"%s",
                  "providerRefundRequestId":null,
                  "providerRefundId":null,
                  "amount":120000,
                  "currency":"KRW",
                  "occurredAt":"2026-07-29T00:00:00Z"
                }
                """.formatted(type, orderId, providerRequestId, providerPaymentId))
                .getBytes(StandardCharsets.UTF_8);
    }

    private byte[] refundWebhookBody(long orderId, String providerRefundId) {
        return ("""
                {
                  "type":"refund.succeeded",
                  "merchantOrderReference":"order-%d",
                  "providerRequestId":null,
                  "providerPaymentId":null,
                  "providerRefundRequestId":"provider-refund-request-before-intent",
                  "providerRefundId":"%s",
                  "amount":120000,
                  "currency":"KRW",
                  "occurredAt":"2026-07-29T00:00:00Z"
                }
                """.formatted(orderId, providerRefundId))
                .getBytes(StandardCharsets.UTF_8);
    }

    private String signature(String timestamp, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    "local-fake-webhook-secret-not-production"
                            .getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            ));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return "v1=" + HexFormat.of().formatHex(mac.doFinal(body));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
