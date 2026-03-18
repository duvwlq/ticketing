package com.stageflow.ticketing.dto;

public record QueuePositionResponse(
        String queueToken,
        Long eventId,
        Long position,
        Long estimatedWaitSeconds
) {
}
