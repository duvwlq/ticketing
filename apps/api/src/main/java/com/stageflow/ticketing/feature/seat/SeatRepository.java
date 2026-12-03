package com.stageflow.ticketing.feature.seat;

import java.util.List;
import java.util.Optional;

public interface SeatRepository {

    List<Seat> findByScheduleId(long scheduleId);

    Optional<Seat> findById(long seatId);

    Optional<Seat> findByIdForUpdate(long seatId);

    Optional<Seat> changeStatus(long seatId, SeatStatus expected, SeatStatus target);
}
