package com.stageflow.ticketing.feature.payment;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import com.stageflow.ticketing.feature.payment.PaymentWebhookEventRepository.WebhookApplicationStatus;
import com.stageflow.ticketing.feature.payment.PaymentWebhookEventRepository.WebhookCreateResult;
import com.stageflow.ticketing.feature.payment.PaymentWebhookEventRepository.WebhookEvent;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class PaymentWebhookService {

    private final PaymentWebhookVerifier verifier;
    private final PaymentWebhookEventRepository events;
    private final PaymentRepository payments;
    private final PaymentInitiationService initiation;
    private final PaymentCancellationService cancellation;
    private final PaymentTransactionExecutor transactions;
    private final ObjectMapper objectMapper;
    private final PaymentTelemetry telemetry;
    private final Clock clock;

    public PaymentWebhookService(
            PaymentWebhookVerifier verifier,
            PaymentWebhookEventRepository events,
            PaymentRepository payments,
            PaymentInitiationService initiation,
            PaymentCancellationService cancellation,
            PaymentTransactionExecutor transactions,
            ObjectMapper objectMapper,
            PaymentTelemetry telemetry,
            Clock clock
    ) {
        this.verifier = verifier;
        this.events = events;
        this.payments = payments;
        this.initiation = initiation;
        this.cancellation = cancellation;
        this.transactions = transactions;
        this.objectMapper = objectMapper.copy()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.telemetry = telemetry;
        this.clock = clock;
    }

    public WebhookResult handle(
            String eventId,
            String timestamp,
            String signature,
            byte[] rawBody
    ) {
        try {
            WebhookResult result = handleVerified(
                    eventId, timestamp, signature, rawBody);
            telemetry.webhook(result.replayed()
                    ? "REPLAYED"
                    : result.status().name());
            return result;
        } catch (RuntimeException exception) {
            telemetry.webhook("REJECTED");
            throw exception;
        }
    }

    private WebhookResult handleVerified(
            String eventId,
            String timestamp,
            String signature,
            byte[] rawBody
    ) {
        PaymentWebhookVerifier.VerifiedWebhook verified = verifier.verify(
                eventId, timestamp, signature, rawBody);
        ProviderWebhookPayload payload = parse(rawBody);
        validatePayload(payload);
        WebhookEvent existing = events.findById(eventId).orElse(null);
        if (existing != null) {
            if (!existing.payloadDigest().equals(verified.payloadDigest())) {
                throw new ApiException(ErrorCode.WEBHOOK_EVENT_CONFLICT);
            }
            return WebhookResult.from(existing, true);
        }

        Instant receivedAt = Instant.now(clock);
        WebhookCreateResult createResult = transactions.execute(() -> events.create(
                eventId,
                verified.payloadDigest(),
                payload.type(),
                WebhookApplicationStatus.DEFERRED,
                verified.signedAt(),
                receivedAt
        ));
        WebhookEvent created = createResult.event();
        if (!createResult.created()) {
            if (!created.payloadDigest().equals(verified.payloadDigest())) {
                throw new ApiException(ErrorCode.WEBHOOK_EVENT_CONFLICT);
            }
            return WebhookResult.from(created, true);
        }
        long orderId = parseOrderReference(payload.merchantOrderReference());
        PaymentSnapshot snapshot = payments.findByOrderId(orderId).orElse(null);
        if (snapshot == null) {
            return WebhookResult.from(created, false);
        }
        if (snapshot.order().amount() != payload.amount()
                || !snapshot.order().currency().equals(payload.currency())) {
            throw new ApiException(ErrorCode.WEBHOOK_INVALID);
        }
        WebhookApplicationStatus result = apply(orderId, payload);
        WebhookEvent applied = transactions.execute(() -> events.mark(
                eventId,
                result,
                result == WebhookApplicationStatus.DEFERRED
                        ? null
                        : Instant.now(clock)));
        return WebhookResult.from(applied, false);
    }

    private WebhookApplicationStatus apply(
            long orderId,
            ProviderWebhookPayload payload
    ) {
        return switch (payload.type()) {
            case "payment.approved" -> {
                PaymentSnapshot snapshot = payments.findByOrderId(orderId).orElseThrow();
                if (!snapshot.attempt().providerRequestId()
                        .equals(payload.providerRequestId())) {
                    yield WebhookApplicationStatus.IGNORED;
                }
                initiation.applyVerifiedChargeResult(
                        orderId,
                        PaymentProvider.ChargeResult.approved(
                                payload.providerPaymentId()));
                yield WebhookApplicationStatus.APPLIED;
            }
            case "payment.declined" -> {
                PaymentSnapshot snapshot = payments.findByOrderId(orderId).orElseThrow();
                if (!snapshot.attempt().providerRequestId()
                        .equals(payload.providerRequestId())) {
                    yield WebhookApplicationStatus.IGNORED;
                }
                initiation.applyVerifiedChargeResult(
                        orderId,
                        PaymentProvider.ChargeResult.declined("webhook_declined"));
                yield WebhookApplicationStatus.APPLIED;
            }
            case "refund.succeeded" -> {
                PaymentSnapshot snapshot = payments.findByOrderId(orderId).orElseThrow();
                if (snapshot.refund() == null) {
                    yield WebhookApplicationStatus.DEFERRED;
                }
                if (!snapshot.refund().providerRefundRequestId()
                        .equals(payload.providerRefundRequestId())) {
                    yield WebhookApplicationStatus.IGNORED;
                }
                cancellation.applyVerifiedRefundResult(
                        orderId,
                        PaymentProvider.RefundResult.approved(
                                payload.providerRefundId()));
                yield WebhookApplicationStatus.APPLIED;
            }
            case "refund.failed" -> {
                PaymentSnapshot snapshot = payments.findByOrderId(orderId).orElseThrow();
                if (snapshot.refund() == null) {
                    yield WebhookApplicationStatus.DEFERRED;
                }
                if (!snapshot.refund().providerRefundRequestId()
                        .equals(payload.providerRefundRequestId())) {
                    yield WebhookApplicationStatus.IGNORED;
                }
                cancellation.applyVerifiedRefundResult(
                        orderId,
                        PaymentProvider.RefundResult.declined("webhook_failed"));
                yield WebhookApplicationStatus.APPLIED;
            }
            default -> WebhookApplicationStatus.IGNORED;
        };
    }

    private ProviderWebhookPayload parse(byte[] body) {
        try {
            return objectMapper.readValue(body, ProviderWebhookPayload.class);
        } catch (IOException exception) {
            throw new ApiException(ErrorCode.WEBHOOK_INVALID);
        }
    }

    private void validatePayload(ProviderWebhookPayload payload) {
        if (payload.type() == null || payload.type().isBlank()
                || payload.merchantOrderReference() == null
                || payload.amount() <= 0
                || !"KRW".equals(payload.currency())
                || payload.occurredAt() == null) {
            throw new ApiException(ErrorCode.WEBHOOK_INVALID);
        }
        switch (payload.type()) {
            case "payment.approved" -> {
                requireReference(payload.providerRequestId());
                requireReference(payload.providerPaymentId());
            }
            case "payment.declined" -> requireReference(payload.providerRequestId());
            case "refund.succeeded" -> {
                requireReference(payload.providerRefundRequestId());
                requireReference(payload.providerRefundId());
            }
            case "refund.failed" -> requireReference(payload.providerRefundRequestId());
            default -> {
                // Unsupported but well-formed event types are ledgered as IGNORED.
            }
        }
    }

    private long parseOrderReference(String value) {
        if (value == null || !value.matches("order-[1-9][0-9]*")) {
            throw new ApiException(ErrorCode.WEBHOOK_INVALID);
        }
        try {
            return Long.parseLong(value.substring("order-".length()));
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.WEBHOOK_INVALID);
        }
    }

    private void requireReference(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_-]{8,100}")) {
            throw new ApiException(ErrorCode.WEBHOOK_INVALID);
        }
    }

    public record ProviderWebhookPayload(
            String type,
            String merchantOrderReference,
            String providerRequestId,
            String providerPaymentId,
            String providerRefundRequestId,
            String providerRefundId,
            long amount,
            String currency,
            Instant occurredAt
    ) {
    }

    public record WebhookResult(
            String eventId,
            WebhookApplicationStatus status,
            boolean replayed
    ) {
        static WebhookResult from(WebhookEvent event, boolean replayed) {
            return new WebhookResult(event.eventId(), event.status(), replayed);
        }
    }
}
