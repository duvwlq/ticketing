package com.stageflow.ticketing.feature.payment;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("db")
public class JdbcPaymentWebhookEventRepository
        implements PaymentWebhookEventRepository {

    private final JdbcTemplate jdbc;

    public JdbcPaymentWebhookEventRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<WebhookEvent> findById(String eventId) {
        return jdbc.query("""
                select event_id, payload_digest, event_type, application_status,
                       signed_at, received_at, applied_at
                from payment_webhook_events where event_id = ?
                """, this::map, eventId).stream().findFirst();
    }

    @Override
    public WebhookCreateResult create(
            String eventId,
            String payloadDigest,
            String eventType,
            WebhookApplicationStatus status,
            Instant signedAt,
            Instant receivedAt
    ) {
        try {
            jdbc.update("""
                    insert into payment_webhook_events (
                        event_id, payload_digest, event_type, application_status,
                        signed_at, received_at, applied_at
                    ) values (?, ?, ?, ?, ?, ?, null)
                    """,
                    eventId,
                    payloadDigest,
                    eventType,
                    status.name(),
                    Timestamp.from(signedAt),
                    Timestamp.from(receivedAt)
            );
        } catch (DuplicateKeyException duplicate) {
            return new WebhookCreateResult(findById(eventId).orElseThrow(), false);
        }
        return new WebhookCreateResult(findById(eventId).orElseThrow(), true);
    }

    @Override
    public WebhookEvent mark(
            String eventId,
            WebhookApplicationStatus status,
            Instant appliedAt
    ) {
        int updated = jdbc.update("""
                update payment_webhook_events
                set application_status = ?, applied_at = ?
                where event_id = ?
                """,
                status.name(),
                appliedAt == null ? null : Timestamp.from(appliedAt),
                eventId);
        if (updated != 1) {
            throw new IllegalStateException("Webhook event disappeared");
        }
        return findById(eventId).orElseThrow();
    }

    private WebhookEvent map(ResultSet rs, int row) throws SQLException {
        Timestamp appliedAt = rs.getTimestamp("applied_at");
        return new WebhookEvent(
                rs.getString("event_id"),
                rs.getString("payload_digest"),
                rs.getString("event_type"),
                WebhookApplicationStatus.valueOf(rs.getString("application_status")),
                rs.getTimestamp("signed_at").toInstant(),
                rs.getTimestamp("received_at").toInstant(),
                appliedAt == null ? null : appliedAt.toInstant()
        );
    }
}
