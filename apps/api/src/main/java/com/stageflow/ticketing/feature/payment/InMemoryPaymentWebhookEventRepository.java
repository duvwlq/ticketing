package com.stageflow.ticketing.feature.payment;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("memory")
public class InMemoryPaymentWebhookEventRepository
        implements PaymentWebhookEventRepository {

    private final Map<String, WebhookEvent> events = new HashMap<>();

    @Override
    public synchronized Optional<WebhookEvent> findById(String eventId) {
        return Optional.ofNullable(events.get(eventId));
    }

    @Override
    public synchronized WebhookCreateResult create(
            String eventId,
            String payloadDigest,
            String eventType,
            WebhookApplicationStatus status,
            Instant signedAt,
            Instant receivedAt
    ) {
        WebhookEvent event = new WebhookEvent(
                eventId, payloadDigest, eventType, status,
                signedAt, receivedAt, null);
        WebhookEvent existing = events.putIfAbsent(eventId, event);
        return new WebhookCreateResult(
                existing == null ? event : existing,
                existing == null
        );
    }

    @Override
    public synchronized WebhookEvent mark(
            String eventId,
            WebhookApplicationStatus status,
            Instant appliedAt
    ) {
        WebhookEvent current = events.get(eventId);
        if (current == null) {
            throw new IllegalStateException("Webhook event disappeared");
        }
        WebhookEvent changed = new WebhookEvent(
                current.eventId(), current.payloadDigest(), current.eventType(),
                status, current.signedAt(), current.receivedAt(), appliedAt);
        events.put(eventId, changed);
        return changed;
    }
}
