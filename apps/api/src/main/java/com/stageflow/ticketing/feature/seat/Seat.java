package com.stageflow.ticketing.feature.seat;

public record Seat(
        long id,
        long scheduleId,
        String seatNumber,
        String grade,
        long price,
        SeatStatus status
) {
    public Seat withStatus(SeatStatus newStatus) {
        return new Seat(id, scheduleId, seatNumber, grade, price, newStatus);
    }
}
