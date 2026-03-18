package com.stageflow.ticketing.dto;

import java.time.LocalDateTime;
import java.util.List;

public record EventResponse(
        Long eventId,
        String title,
        String venue,
        String description,
        List<ScheduleSummary> schedules
) {
    public record ScheduleSummary(
            Long scheduleId,
            LocalDateTime showTime
    ) {
    }
}
