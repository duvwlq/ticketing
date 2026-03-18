package com.stageflow.ticketing.queue;

import java.time.LocalDateTime;

public record QueueToken(
        Long eventId,
        Long userId,
        String token,
        LocalDateTime expiresAt
) {

    public boolean isExpired(LocalDateTime now) {
        return expiresAt != null && now.isAfter(expiresAt);
    }
}
