package com.stageflow.ticketing.feature.event;

import java.time.Instant;

public record Event(
        long id,
        String title,
        String venue,
        Instant bookingOpenAt,
        Instant bookingCloseAt
) {
}
