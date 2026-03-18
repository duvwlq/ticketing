package com.stageflow.ticketing.dto;

public record QueueJoinResponse(
        String queueToken,
        Long userId,
        Long eventId,
        Long position
) {
}
