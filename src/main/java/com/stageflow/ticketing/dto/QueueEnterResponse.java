package com.stageflow.ticketing.dto;

public record QueueEnterResponse(
        String queueToken,
        Long eventId,
        boolean enterAllowed,
        Long expiresInSeconds
) {
}
