package com.stageflow.ticketing.feature.queue;

import java.time.Instant;

public record QueueEntry(
        String token,
        long eventId,
        long userId,
        long position,
        QueueEntryStatus status,
        Instant enteredAt,
        Instant expiresAt
) {
    public boolean allowed() {
        return status == QueueEntryStatus.ALLOWED;
    }

    public boolean isExpiredAt(Instant now) {
        return status.isActive() && expiresAt.isBefore(now);
    }

    public QueueEntry withStatus(QueueEntryStatus newStatus) {
        return new QueueEntry(token, eventId, userId, position, newStatus, enteredAt, expiresAt);
    }

    public QueueEntry withPosition(long newPosition) {
        return new QueueEntry(token, eventId, userId, newPosition, status, enteredAt, expiresAt);
    }
}
