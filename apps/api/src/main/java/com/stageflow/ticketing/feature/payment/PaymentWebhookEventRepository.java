package com.stageflow.ticketing.feature.payment;

import java.time.Instant;
import java.util.Optional;

public interface PaymentWebhookEventRepository {

    Optional<WebhookEvent> findById(String eventId);

    WebhookCreateResult create(
            String eventId,
            String payloadDigest,
            String eventType,
            WebhookApplicationStatus status,
            Instant signedAt,
            Instant receivedAt
    );

    WebhookEvent mark(
            String eventId,
            WebhookApplicationStatus status,
            Instant appliedAt
    );

    record WebhookEvent(
            String eventId,
            String payloadDigest,
            String eventType,
            WebhookApplicationStatus status,
            Instant signedAt,
            Instant receivedAt,
            Instant appliedAt
    ) {
    }

    record WebhookCreateResult(WebhookEvent event, boolean created) {
    }

    enum WebhookApplicationStatus {
        APPLIED,
        IGNORED,
        DEFERRED
    }
}
