package com.stageflow.ticketing.dto;

import java.time.LocalDateTime;

public record ReservationDetailResponse(
        Long reservationId,
        Long userId,
        String userName,
        Long eventId,
        String eventTitle,
        Long scheduleId,
        LocalDateTime scheduleStartAt,
        Long seatId,
        String seatNumber,
        String seatStatus,
        String reservationStatus,
        LocalDateTime reservedAt
) {
}
