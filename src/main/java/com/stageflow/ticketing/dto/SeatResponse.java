package com.stageflow.ticketing.dto;

import java.math.BigDecimal;

public record SeatResponse(
        Long seatId,
        Long scheduleId,
        String seatNumber,
        BigDecimal price,
        String status
) {
}
