package com.stageflow.ticketing.feature.reservation;

import java.time.Instant;

public record Reservation(
        long id,
        long userId,
        long seatId,
        ReservationStatus status,
        Instant reservedAt,
        Instant expiresAt
) {
    public Reservation withStatus(ReservationStatus newStatus) {
        return new Reservation(id, userId, seatId, newStatus, reservedAt, expiresAt);
    }
}
