package com.stageflow.ticketing.feature.reservation.persistence;

import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import java.time.Instant;

public record ReservationDetailJpaRow(
        long reservationId,
        long userId,
        long seatId,
        ReservationStatus reservationStatus,
        Instant reservedAt,
        Instant expiresAt,
        SeatStatus seatStatus
) {
}
