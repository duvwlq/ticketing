package com.stageflow.ticketing.dto;

import java.time.LocalDateTime;

public record ReservationResponse(
        Long reservationId,
        Long userId,
        Long seatId,
        String reservationStatus,
        LocalDateTime reservedAt
) {
}
