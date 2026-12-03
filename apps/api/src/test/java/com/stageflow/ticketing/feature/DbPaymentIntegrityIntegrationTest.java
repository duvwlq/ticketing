package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stageflow.ticketing.feature.payment.FakePaymentProvider;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.ChargeScenario;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.RefundScenario;
import com.stageflow.ticketing.feature.payment.DeterministicPaymentSettlementFaultInjector;
import com.stageflow.ticketing.feature.payment.DeterministicPaymentSettlementFaultInjector.SimulatedPaymentProcessCrash;
import com.stageflow.ticketing.feature.payment.PaymentCancellationService;
import com.stageflow.ticketing.feature.payment.PaymentInitiationService;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationKind;
import com.stageflow.ticketing.feature.payment.PaymentManualReviewService;
import com.stageflow.ticketing.feature.payment.PaymentReconciliationService;
import com.stageflow.ticketing.feature.payment.PaymentRepository;
import com.stageflow.ticketing.feature.payment.PaymentWebhookService;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.time.Instant;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles({"db", "identity-harness"})
@TestPropertySource(properties = {
        "spring.flyway.locations=classpath:db/migration,classpath:db/testdata"
})
@Testcontainers
class DbPaymentIntegrityIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withUrlParam("connectionTimeZone", "UTC")
            .withUrlParam("forceConnectionTimeZoneToSession", "true")
            .withUrlParam("connectTimeout", "5000")
            .withUrlParam("socketTimeout", "5000");

    @Autowired
    private PaymentInitiationService payments;

    @Autowired
    private PaymentCancellationService cancellations;

    @Autowired
    private PaymentReconciliationService reconciliation;

    @Autowired
    private PaymentManualReviewService manualReview;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentWebhookService webhooks;

    @Autowired
    private QueueEntryService queueEntries;

    @Autowired
    private QueueEntryRepository queueRepository;

    @Autowired
    private ReservationCreationService reservations;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private DeterministicPaymentSettlementFaultInjector faultInjector;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetMutableState() {
        jdbc.update("delete from payment_idempotency");
        jdbc.update("delete from payment_operator_actions");
        jdbc.update("delete from payment_refunds");
        jdbc.update("delete from payments");
        jdbc.update("delete from payment_attempts");
        jdbc.update("delete from payment_webhook_events");
        jdbc.update("delete from payment_orders");
        jdbc.update("delete from reservations");
        jdbc.update("delete from queue_entries");
        jdbc.update("update seats set status = 'AVAILABLE'");
        provider.reset();
        faultInjector.reset();
    }

    @Test
    void sameKeyCompetitionCreatesOneOrderAttemptChargeAndSettlement() throws Exception {
        Reservation reservation = pendingReservation(11, 301);
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<OrderStatus>> calls = new ArrayList<>();
            for (int index = 0; index < 16; index++) {
                calls.add(() -> payments.initiate(
                                "mysql-payment-key-0001", reservation.id(), 11)
                        .snapshot().order().status());
            }

            List<OrderStatus> results = pool.invokeAll(calls).stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .toList();

            assertThat(results).allMatch(status ->
                    status == OrderStatus.PROCESSING || status == OrderStatus.PAID);
            assertThat(payments.initiate(
                            "mysql-payment-key-0001", reservation.id(), 11)
                    .snapshot().order().status()).isEqualTo(OrderStatus.PAID);
            assertThat(provider.chargeCalls()).isOne();
            assertThat(count("payment_orders")).isOne();
            assertThat(count("payment_attempts")).isOne();
            assertThat(count("payments")).isOne();
            assertThat(jdbc.queryForObject(
                    "select status from reservations where id = ?",
                    String.class,
                    reservation.id()
            )).isEqualTo("CONFIRMED");
            assertThat(jdbc.queryForObject(
                    "select status from seats where id = 301",
                    String.class
            )).isEqualTo("SOLD");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void databasePreventsRefundAmountFromExceedingCapture() {
        Reservation reservation = pendingReservation(12, 302);
        long orderId = payments.initiate(
                        "mysql-payment-key-0002", reservation.id(), 12)
                .snapshot().order().id();

        assertThatThrownBy(() -> jdbc.update("""
                update payments set refunded_amount = amount + 1 where order_id = ?
                """, orderId))
                .isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForObject(
                "select refunded_amount from payments where order_id = ?",
                Long.class,
                orderId
        )).isZero();
    }

    @Test
    void databaseRejectsNonPositiveOrNonKrwOrderMoney() {
        Reservation reservation = pendingReservation(13, 309);

        assertThatThrownBy(() -> jdbc.update("""
                insert into payment_orders (
                    reservation_id, user_id, seat_id, amount, currency,
                    status, created_at, updated_at
                ) values (?, 13, 309, 0, 'KRW', 'PROCESSING', now(6), now(6))
                """, reservation.id()))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("""
                insert into payment_orders (
                    reservation_id, user_id, seat_id, amount, currency,
                    status, created_at, updated_at
                ) values (?, 13, 309, 120000, 'USD', 'PROCESSING', now(6), now(6))
                """, reservation.id()))
                .isInstanceOf(DataAccessException.class);

        assertThat(count("payment_orders")).isZero();
    }

    @Test
    void retryUsesSameOrderAndCreatesOneAdditionalAttempt() {
        provider.scriptNextCharge(ChargeScenario.DECLINE);
        provider.scriptNextCharge(ChargeScenario.APPROVE);
        Reservation reservation = pendingReservation(13, 303);
        long orderId = payments.initiate(
                        "mysql-retry-init-0001", reservation.id(), 13)
                .snapshot().order().id();

        var retried = payments.retry(
                "mysql-retry-request-0001", orderId, 13).snapshot();
        var replayed = payments.retry(
                "mysql-retry-request-0001", orderId, 13).snapshot();

        assertThat(retried.order().id()).isEqualTo(orderId);
        assertThat(retried.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(replayed.order().status()).isEqualTo(OrderStatus.PAID);
        assertThat(provider.chargeCalls()).isEqualTo(2);
        assertThat(count("payment_orders")).isOne();
        assertThat(count("payment_attempts")).isEqualTo(2);
        assertThat(count("payments")).isOne();
    }

    @Test
    void concurrentDuplicateWebhookHasOneMysqlLedgerWinner() throws Exception {
        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        Reservation reservation = pendingReservation(13, 306);
        var initiated = payments.initiate(
                "mysql-webhook-init-0001", reservation.id(), 13).snapshot();
        byte[] body = paymentWebhookBody(
                initiated.order().id(),
                initiated.attempt().providerRequestId(),
                "mysql-provider-payment-01"
        );
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String signature = signature(timestamp, body);
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<PaymentWebhookService.WebhookResult>> calls =
                    new ArrayList<>();
            for (int index = 0; index < 16; index++) {
                calls.add(() -> webhooks.handle(
                        "mysql-event-payment-0001",
                        timestamp,
                        signature,
                        body
                ));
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
            assertThat(results)
                    .filteredOn(PaymentWebhookService.WebhookResult::replayed)
                    .hasSize(15);
        } finally {
            pool.shutdownNow();
        }

        assertThat(count("payment_webhook_events")).isOne();
        assertThat(jdbc.queryForObject("""
                select application_status from payment_webhook_events
                where event_id = 'mysql-event-payment-0001'
                """, String.class)).isEqualTo("APPLIED");
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, initiated.order().id())).isEqualTo("PAID");
        assertThat(jdbc.queryForObject("""
                select status from reservations where id = ?
                """, String.class, reservation.id())).isEqualTo("CONFIRMED");
        assertThat(jdbc.queryForObject("""
                select status from seats where id = ?
                """, String.class, reservation.seatId())).isEqualTo("SOLD");
    }

    @Test
    void duplicateProviderPaymentReferenceRollsBackSecondSettlement() {
        Reservation firstReservation = pendingReservation(11, 301);
        var first = payments.initiate(
                "mysql-provider-ref-first-1", firstReservation.id(), 11).snapshot();
        String existingProviderPaymentId = first.payment().providerPaymentId();

        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        Reservation secondReservation = pendingReservation(12, 302);
        var second = payments.initiate(
                "mysql-provider-ref-second", secondReservation.id(), 12).snapshot();
        byte[] body = paymentWebhookBody(
                second.order().id(),
                second.attempt().providerRequestId(),
                existingProviderPaymentId
        );
        String timestamp = Long.toString(Instant.now().getEpochSecond());

        assertThatThrownBy(() -> webhooks.handle(
                "mysql-event-duplicate-provider-ref",
                timestamp,
                signature(timestamp, body),
                body
        )).isInstanceOf(DataAccessException.class);

        assertThat(count("payments")).isOne();
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, first.order().id())).isEqualTo("PAID");
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, second.order().id())).isEqualTo("PROCESSING");
        assertThat(jdbc.queryForObject("""
                select status from reservations where id = ?
                """, String.class, secondReservation.id())).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("""
                select status from seats where id = ?
                """, String.class, secondReservation.seatId())).isEqualTo("HELD");
    }

    @Test
    void mysqlDurableIntentRecoversChargeAndRefundAfterSimulatedProcessCrash() {
        Reservation reservation = pendingReservation(11, 307);
        faultInjector.failAfterNextChargeApproval();

        assertThatThrownBy(() -> payments.initiate(
                "mysql-crash-charge-0001", reservation.id(), 11))
                .isInstanceOf(SimulatedPaymentProcessCrash.class);
        long orderId = paymentRepository.findByReservationId(reservation.id())
                .orElseThrow()
                .order()
                .id();
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, orderId)).isEqualTo("PROCESSING");
        assertThat(jdbc.queryForObject("""
                select status from payment_attempts where order_id = ?
                """, String.class, orderId)).isEqualTo("REQUESTED");
        assertThat(count("payments")).isZero();
        assertThat(provider.chargeCalls()).isOne();

        var chargeRecovery = reconciliation.runAt(
                Instant.now().plusSeconds(31), 10);
        assertThat(chargeRecovery.resolved()).isOne();
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, orderId)).isEqualTo("PAID");
        assertThat(count("payments")).isOne();
        assertThat(provider.chargeCalls()).isOne();

        faultInjector.failAfterNextRefundApproval();
        assertThatThrownBy(() -> cancellations.cancel(
                "mysql-crash-refund-001", orderId, 11))
                .isInstanceOf(SimulatedPaymentProcessCrash.class);
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, orderId)).isEqualTo("CANCEL_PENDING");
        assertThat(jdbc.queryForObject("""
                select status from payment_refunds where payment_id = (
                    select id from payments where order_id = ?
                )
                """, String.class, orderId)).isEqualTo("REQUESTED");
        assertThat(jdbc.queryForObject("""
                select refunded_amount from payments where order_id = ?
                """, Long.class, orderId)).isZero();
        assertThat(provider.refundCalls()).isOne();

        var refundRecovery = reconciliation.runAt(
                Instant.now().plusSeconds(31), 10);
        assertThat(refundRecovery.resolved()).isOne();
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, orderId)).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("""
                select refunded_amount = amount from payments where order_id = ?
                """, Boolean.class, orderId)).isTrue();
        assertThat(jdbc.queryForObject("""
                select status from reservations where id = ?
                """, String.class, reservation.id())).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("""
                select status from seats where id = ?
                """, String.class, reservation.seatId())).isEqualTo("AVAILABLE");
        assertThat(provider.refundCalls()).isOne();
    }

    @Test
    void approvalAfterHoldDeadlineExpiresInventoryAndConvergesThroughCompensation() {
        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        Reservation reservation = pendingReservation(12, 308);
        var initiated = payments.initiate(
                "mysql-expired-approval-01", reservation.id(), 12).snapshot();
        jdbc.update("""
                update reservations
                set expires_at = timestampadd(microsecond, 1, reserved_at)
                where id = ?
                """, reservation.id());
        provider.approvePendingCharge(initiated.attempt().providerRequestId());

        Instant firstRun = Instant.now().plusSeconds(31);
        var settlement = reconciliation.runAt(firstRun, 10);
        assertThat(settlement.pending()).isOne();
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, initiated.order().id()))
                .isEqualTo("COMPENSATION_REQUIRED");
        assertThat(jdbc.queryForObject("""
                select status from payments where order_id = ?
                """, String.class, initiated.order().id()))
                .isEqualTo("COMPENSATION_REQUIRED");
        assertThat(jdbc.queryForObject("""
                select status from reservations where id = ?
                """, String.class, reservation.id())).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("""
                select status from seats where id = ?
                """, String.class, reservation.seatId())).isEqualTo("AVAILABLE");

        var compensation = reconciliation.runAt(firstRun.plusSeconds(31), 10);
        assertThat(compensation.resolved()).isOne();
        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, initiated.order().id())).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("""
                select status from payments where order_id = ?
                """, String.class, initiated.order().id())).isEqualTo("REFUNDED");
        assertThat(jdbc.queryForObject("""
                select refunded_amount = amount from payments where order_id = ?
                """, Boolean.class, initiated.order().id())).isTrue();
        assertThat(jdbc.queryForObject("""
                select status from reservations where id = ?
                """, String.class, reservation.id())).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("""
                select status from seats where id = ?
                """, String.class, reservation.seatId())).isEqualTo("AVAILABLE");
        assertThat(provider.chargeCalls()).isOne();
        assertThat(provider.refundCalls()).isOne();
    }

    @Test
    void concurrentRefundAndWorkersCreateOneRefundAndReleaseInventoryOnce()
            throws Exception {
        Reservation reservation = pendingReservation(11, 304);
        long orderId = payments.initiate(
                        "mysql-refund-init-0001", reservation.id(), 11)
                .snapshot().order().id();
        provider.scriptNextRefund(RefundScenario.RESPONSE_LOST_AFTER_REFUND);
        var cancelPool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<OrderStatus>> calls = new ArrayList<>();
            for (int index = 0; index < 16; index++) {
                calls.add(() -> cancellations.cancel(
                                "mysql-refund-cancel-0001", orderId, 11)
                        .snapshot().order().status());
            }
            List<OrderStatus> results = cancelPool.invokeAll(calls).stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .toList();
            assertThat(results).allMatch(status ->
                    status == OrderStatus.CANCEL_PENDING);
        } finally {
            cancelPool.shutdownNow();
        }
        assertThat(provider.refundCalls()).isOne();
        assertThat(count("payment_refunds")).isOne();

        Instant runAt = Instant.now().plusSeconds(31);
        var workerPool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<PaymentReconciliationService.ReconciliationResult>> workers =
                    List.of(
                            () -> reconciliation.runAt(runAt, 10),
                            () -> reconciliation.runAt(runAt, 10));
            List<PaymentReconciliationService.ReconciliationResult> results =
                    workerPool.invokeAll(workers).stream()
                            .map(future -> {
                                try {
                                    return future.get();
                                } catch (Exception exception) {
                                    throw new IllegalStateException(exception);
                                }
                            })
                            .toList();
            assertThat(results.stream().mapToInt(
                    PaymentReconciliationService.ReconciliationResult::claimed).sum())
                    .isOne();
        } finally {
            workerPool.shutdownNow();
        }

        assertThat(jdbc.queryForObject("""
                select status from payment_orders where id = ?
                """, String.class, orderId)).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("""
                select refunded_amount = amount from payments where order_id = ?
                """, Boolean.class, orderId)).isTrue();
        assertThat(jdbc.queryForObject("""
                select status from reservations where id = ?
                """, String.class, reservation.id())).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("""
                select status from seats where id = ?
                """, String.class, reservation.seatId())).isEqualTo("AVAILABLE");
        assertThat(count("payment_refunds")).isOne();
        assertThat(provider.refundCalls()).isOne();
    }

    @Test
    void operatorManualReviewRequeueIsDurableAndAudited() {
        provider.scriptNextCharge(ChargeScenario.DECLINE);
        Reservation reservation = pendingReservation(12, 305);
        long orderId = payments.initiate(
                        "mysql-manual-init-0001", reservation.id(), 12)
                .snapshot().order().id();
        paymentRepository.markManualReview(
                orderId, ReconciliationKind.CHARGE, Instant.now());

        assertThat(manualReview.list(20)).extracting(snapshot ->
                snapshot.order().id()).containsExactly(orderId);
        var requeued = manualReview.requeue(
                orderId, "operator", "provider dashboard reviewed");

        assertThat(requeued.order().status()).isEqualTo(OrderStatus.PROCESSING);
        assertThat(jdbc.queryForObject("""
                select count(*) from payment_operator_actions
                where order_id = ? and action = 'REQUEUE_MANUAL_REVIEW'
                """, Integer.class, orderId)).isOne();
        assertThat(jdbc.queryForObject("""
                select reason from payment_operator_actions where order_id = ?
                """, String.class, orderId))
                .isEqualTo("provider dashboard reviewed");
    }

    private Reservation pendingReservation(long userId, long seatId) {
        QueueEntry waiting = queueEntries.enter(1, userId);
        QueueEntry allowed = queueRepository.changeStatus(
                waiting.token(),
                QueueEntryStatus.WAITING,
                QueueEntryStatus.ALLOWED
        ).orElseThrow();
        return reservations.create(allowed.token(), userId, seatId);
    }

    private long count(String table) {
        Long count = jdbc.queryForObject("select count(*) from " + table, Long.class);
        return count == null ? 0 : count;
    }

    private byte[] paymentWebhookBody(
            long orderId,
            String providerRequestId,
            String providerPaymentId
    ) {
        return ("""
                {
                  "type":"payment.approved",
                  "merchantOrderReference":"order-%d",
                  "providerRequestId":"%s",
                  "providerPaymentId":"%s",
                  "providerRefundRequestId":null,
                  "providerRefundId":null,
                  "amount":120000,
                  "currency":"KRW",
                  "occurredAt":"2026-07-29T00:00:00Z"
                }
                """.formatted(orderId, providerRequestId, providerPaymentId))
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
