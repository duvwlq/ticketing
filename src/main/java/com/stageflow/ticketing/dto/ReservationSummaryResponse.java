package com.stageflow.ticketing.dto;

import java.time.LocalDateTime;

public record ReservationSummaryResponse(
        Long reservationId,
        Long seatId,
        String seatNumber,
        Long scheduleId,
        LocalDateTime scheduleStartAt,
        String reservationStatus,
        String seatStatus,
        LocalDateTime reservedAt
) {
}