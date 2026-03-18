package com.stageflow.ticketing.dto;

import java.time.LocalDateTime;

public record ScheduleResponse(
        Long scheduleId,
        LocalDateTime showTime
) {
}