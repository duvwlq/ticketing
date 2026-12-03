package com.stageflow.ticketing.feature.queue.persistence;

import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "queue_entries")
public class QueueEntryJpaEntity {

    @Id
    private String token;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QueueEntryStatus status;

    @Column(name = "entered_at", nullable = false)
    private Instant enteredAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected QueueEntryJpaEntity() {
    }

    public QueueEntryJpaEntity(
            String token,
            Long eventId,
            Long userId,
            Long position,
            QueueEntryStatus status,
            Instant enteredAt,
            Instant expiresAt
    ) {
        this.token = token;
        this.eventId = eventId;
        this.userId = userId;
        this.position = position;
        this.status = status;
        this.enteredAt = enteredAt;
        this.expiresAt = expiresAt;
    }

    public String getToken() {
        return token;
    }

    public Long getEventId() {
        return eventId;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getPosition() {
        return position;
    }

    public QueueEntryStatus getStatus() {
        return status;
    }

    public Instant getEnteredAt() {
        return enteredAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
