package com.stageflow.ticketing.dto;

import java.time.LocalDateTime;
import java.util.List;

public record EventDetailResponse(
        Long eventId,
        String title,
        String venue,
        String description,
        List<ScheduleInfo> schedules
) {
    public record ScheduleInfo(
            Long scheduleId,
            LocalDateTime startAt
    ) {
    }
}
