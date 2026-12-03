package com.stageflow.ticketing.feature.reservation;

import com.stageflow.ticketing.feature.seat.SeatStatus;

public record ReservationDetail(Reservation reservation, SeatStatus seatStatus) {
}
