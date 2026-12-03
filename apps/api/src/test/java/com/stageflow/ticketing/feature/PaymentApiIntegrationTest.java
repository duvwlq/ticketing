package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.ChargeScenario;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.RefundScenario;
import com.stageflow.ticketing.feature.payment.PaymentInitiationService;
import com.stageflow.ticketing.feature.payment.PaymentRepository;
import com.stageflow.ticketing.feature.payment.PaymentReconciliationService;
import com.stageflow.ticketing.feature.member.MemberAccountService;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import com.stageflow.ticketing.feature.reservation.ReservationTransitionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PaymentApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private QueueEntryService queueEntries;

    @Autowired
    private QueueEntryRepository queueRepository;

    @Autowired
    private ReservationCreationService reservations;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentReconciliationService reconciliation;

    @Autowired
    private PaymentInitiationService paymentInitiation;

    @Autowired
    private MemberAccountService memberAccounts;

    @Autowired
    private ReservationTransitionService reservationTransitions;

    @BeforeEach
    void resetProvider() {
        provider.reset();
    }

    @Test
    @WithUserDetails("user11")
    void approvedPaymentSettlesReservationAndIdempotentReplayDoesNotRecharge() throws Exception {
        Reservation reservation = pendingReservation(11, 301);
        String body = """
                {
                  "reservationId":%d,
                  "amount":1,
                  "currency":"USD",
                  "userId":13,
                  "status":"PAID"
                }
                """.formatted(reservation.id());

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "payment-key-user11-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationId").value(reservation.id()))
                .andExpect(jsonPath("$.amount").value(120000))
                .andExpect(jsonPath("$.currency").value("KRW"))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.attemptStatus").value("APPROVED"))
                .andExpect(jsonPath("$.paymentStatus").value("CAPTURED"))
                .andExpect(jsonPath("$.refundedAmount").value(0));

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "payment-key-user11-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        mockMvc.perform(get("/api/reservations/{id}", reservation.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.seatStatus").value("SOLD"));

        assertThat(provider.chargeCalls()).isOne();

        long orderId = paymentRepository.findByReservationId(reservation.id())
                .orElseThrow()
                .order()
                .id();
        mockMvc.perform(post("/api/payments/{orderId}/cancel", orderId)
                        .header("Idempotency-Key", "payment-key-user11-0001"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_CONFLICT"));

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().refund())
                .isNull();
        assertThat(provider.refundCalls()).isZero();

        provider.scriptNextRefund(RefundScenario.RESPONSE_LOST_AFTER_REFUND);
        mockMvc.perform(post("/api/payments/{orderId}/cancel", orderId)
                        .header("Idempotency-Key", "refund-key-user11-00001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCEL_PENDING"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUND_PENDING"))
                .andExpect(jsonPath("$.refundedAmount").value(0));

        mockMvc.perform(post("/api/payments/{orderId}/cancel", orderId)
                        .header("Idempotency-Key", "refund-key-user11-00001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCEL_PENDING"));

        var refundRecovery = reconciliation.runAt(
                Instant.now().plusSeconds(31), 10);
        assertThat(refundRecovery.resolved()).isOne();

        mockMvc.perform(get("/api/payments/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.refundedAmount").value(120000));

        mockMvc.perform(get("/api/reservations/{id}", reservation.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.seatStatus").value("AVAILABLE"));

        assertThat(provider.refundCalls()).isOne();
    }

    @Test
    void sameIdempotencyKeyWithDifferentActorOrTargetConflictsWithoutMutation() {
        String sharedKey = "shared-payment-key-0001";
        Reservation first = pendingReservation(11, 306);
        paymentInitiation.initiate(sharedKey, first.id(), 11);

        Reservation differentTarget = pendingReservation(11, 307);
        Reservation differentActor = pendingReservation(12, 308);
        try {
            assertThatThrownBy(() -> paymentInitiation.initiate(
                    sharedKey, differentTarget.id(), 11))
                    .isInstanceOf(ApiException.class)
                    .extracting(exception -> ((ApiException) exception).errorCode())
                    .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);

            assertThatThrownBy(() -> paymentInitiation.initiate(
                    sharedKey, differentActor.id(), 12))
                    .isInstanceOf(ApiException.class)
                    .extracting(exception -> ((ApiException) exception).errorCode())
                    .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);

            assertThat(provider.chargeCalls()).isOne();
            assertThat(paymentRepository.findByReservationId(differentTarget.id()))
                    .isEmpty();
            assertThat(paymentRepository.findByReservationId(differentActor.id()))
                    .isEmpty();
        } finally {
            reservationTransitions.cancel(differentTarget.id(), 11);
            reservationTransitions.cancel(differentActor.id(), 12);
        }
    }

    @Test
    @WithUserDetails("user12")
    void responseLossLeavesDurableUnknownWithoutSecondCharge() throws Exception {
        provider.scriptNextCharge(ChargeScenario.RESPONSE_LOST_AFTER_APPROVAL);
        Reservation reservation = pendingReservation(12, 302);
        String body = "{\"reservationId\":" + reservation.id() + "}";

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "payment-key-user12-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.attemptStatus").value("UNKNOWN"))
                .andExpect(jsonPath("$.paymentStatus").doesNotExist());

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "payment-key-user12-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptStatus").value("UNKNOWN"));

        mockMvc.perform(get("/api/reservations/{id}", reservation.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.seatStatus").value("HELD"));

        assertThat(provider.chargeCalls()).isOne();

        var recovery = reconciliation.runAt(Instant.now().plusSeconds(31), 10);
        assertThat(recovery.resolved()).isOne();

        mockMvc.perform(get("/api/payments/{orderId}",
                        paymentRepository.findByReservationId(reservation.id())
                                .orElseThrow().order().id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.attemptStatus").value("APPROVED"));

        mockMvc.perform(get("/api/reservations/{id}", reservation.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.seatStatus").value("SOLD"));
    }

    @Test
    @WithUserDetails("user11")
    void declinedPaymentRetriesOnSameOrderAndReplayDoesNotRecharge() throws Exception {
        provider.scriptNextCharge(ChargeScenario.DECLINE);
        provider.scriptNextCharge(ChargeScenario.APPROVE);
        Reservation reservation = pendingReservation(11, 304);

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "payment-decline-user11-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservation.id() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAYMENT_FAILED"))
                .andExpect(jsonPath("$.attemptStatus").value("DECLINED"));

        long orderId = paymentRepository.findByReservationId(reservation.id())
                .orElseThrow().order().id();
        mockMvc.perform(post("/api/payments/{orderId}/retry", orderId)
                        .header("Idempotency-Key", "payment-retry-user11-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.attemptStatus").value("APPROVED"))
                .andExpect(jsonPath("$.paymentStatus").value("CAPTURED"));

        mockMvc.perform(post("/api/payments/{orderId}/retry", orderId)
                        .header("Idempotency-Key", "payment-retry-user11-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId))
                .andExpect(jsonPath("$.status").value("PAID"));

        assertThat(provider.chargeCalls()).isEqualTo(2);
        mockMvc.perform(get("/api/reservations/{id}", reservation.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.seatStatus").value("SOLD"));
    }

    @Test
    @WithUserDetails("user13")
    void rejectsMalformedIdempotencyKeyBeforeCallingProvider() throws Exception {
        Reservation reservation = pendingReservation(13, 303);

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "short")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservation.id() + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_INVALID"));

        assertThat(provider.chargeCalls()).isZero();

        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "payment-key-user13-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservation.id() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attemptStatus").value("UNKNOWN"));

        long orderId = paymentRepository.findByReservationId(reservation.id())
                .orElseThrow().order().id();
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        byte[] body = webhookBody(
                orderId, "provider-payment-00013", "2026-07-29T00:00:00Z");

        mockMvc.perform(post("/api/payment-webhooks/provider-neutral")
                        .header("X-StageFlow-Event-Id", "event-user13-0001")
                        .header("X-StageFlow-Timestamp", timestamp)
                        .header("X-StageFlow-Signature", signature(timestamp, body))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.replayed").value(false));

        mockMvc.perform(post("/api/payment-webhooks/provider-neutral")
                        .header("X-StageFlow-Event-Id", "event-user13-0001")
                        .header("X-StageFlow-Timestamp", timestamp)
                        .header("X-StageFlow-Signature", signature(timestamp, body))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true));

        byte[] conflicting = webhookBody(
                orderId, "provider-payment-other", "2026-07-29T00:00:01Z");
        mockMvc.perform(post("/api/payment-webhooks/provider-neutral")
                        .header("X-StageFlow-Event-Id", "event-user13-0001")
                        .header("X-StageFlow-Timestamp", timestamp)
                        .header("X-StageFlow-Signature",
                                signature(timestamp, conflicting))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conflicting))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WEBHOOK_EVENT_CONFLICT"));

        mockMvc.perform(get("/api/payments/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paymentStatus").value("CAPTURED"));
    }

    @Test
    @WithUserDetails("user13")
    void inactiveMemberCannotStartPaymentAndLedgerDoesNotChange() throws Exception {
        Reservation reservation = pendingReservation(13, 305);
        var suspended = memberAccounts.suspend(13, 0, "payment risk review");
        try {
            mockMvc.perform(post("/api/payments")
                            .header("Idempotency-Key", "inactive-payment-user13")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reservationId\":" + reservation.id() + "}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("MEMBER_NOT_ACTIVE"));

            assertThat(paymentRepository.findByReservationId(reservation.id())).isEmpty();
            assertThat(provider.chargeCalls()).isZero();
            mockMvc.perform(get("/api/reservations/{id}", reservation.id()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.seatStatus").value("HELD"));
        } finally {
            memberAccounts.reactivate(
                    suspended.id(), suspended.version(), "test cleanup");
        }
    }

    private Reservation pendingReservation(long userId, long seatId) {
        QueueEntry waiting = queueEntries.enter(1, userId);
        QueueEntry allowed = queueRepository.changeStatus(
                waiting.token(), QueueEntryStatus.WAITING, QueueEntryStatus.ALLOWED)
                .orElseThrow();
        return reservations.create(allowed.token(), userId, seatId);
    }

    private byte[] webhookBody(long orderId, String providerPaymentId, String occurredAt) {
        String providerRequestId = paymentRepository.findByOrderId(orderId)
                .orElseThrow()
                .attempt()
                .providerRequestId();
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
                  "occurredAt":"%s"
                }
                """.formatted(
                        orderId,
                        providerRequestId,
                        providerPaymentId,
                        occurredAt))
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
