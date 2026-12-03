package com.stageflow.ticketing.feature.event;

import java.time.Instant;

public record EventSchedule(
        long id,
        long eventId,
        Instant startsAt,
        Instant bookingStartAt
) {
}
