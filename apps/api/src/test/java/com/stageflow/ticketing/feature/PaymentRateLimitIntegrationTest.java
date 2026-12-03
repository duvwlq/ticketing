package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stageflow.ticketing.feature.payment.FakePaymentProvider;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.ChargeScenario;
import com.stageflow.ticketing.feature.payment.PaymentRepository;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "demo", "identity-harness"})
@TestPropertySource(properties = {
        "ticketing.rate-limit.enabled=true",
        "ticketing.rate-limit.policies.user-write.burst-limit=3",
        "ticketing.rate-limit.policies.user-write.sustained-limit=100"
})
@DirtiesContext
class PaymentRateLimitIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private QueueEntryService queueEntries;

    @Autowired
    private QueueEntryRepository queueRepository;

    @Autowired
    private ReservationCreationService reservations;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private FakePaymentProvider provider;

    @Test
    @WithUserDetails("user11")
    void paymentWriteQuotaReturnsRetryAfterWithoutChangingLedger() throws Exception {
        Reservation reservation = pendingReservation();
        provider.scriptNextCharge(ChargeScenario.DECLINE);

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "rate-payment-init-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservation.id() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAYMENT_FAILED"));
        long orderId = payments.findByReservationId(reservation.id())
                .orElseThrow().order().id();

        mockMvc.perform(post("/api/payments/{orderId}/retry", orderId)
                        .header("Idempotency-Key", "rate-payment-retry-0001"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        assertThat(provider.chargeCalls()).isOne();
        var unchanged = payments.findByOrderId(orderId).orElseThrow();
        assertThat(unchanged.order().status().name()).isEqualTo("PAYMENT_FAILED");
        assertThat(unchanged.attempt().attemptNumber()).isOne();
    }

    private Reservation pendingReservation() {
        QueueEntry waiting = queueEntries.enter(1, 11);
        QueueEntry allowed = queueRepository.changeStatus(
                waiting.token(), QueueEntryStatus.WAITING, QueueEntryStatus.ALLOWED)
                .orElseThrow();
        return reservations.create(allowed.token(), 11, 301);
    }
}
