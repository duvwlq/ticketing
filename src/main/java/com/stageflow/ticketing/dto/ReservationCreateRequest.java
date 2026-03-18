package com.stageflow.ticketing.dto;

import jakarta.validation.constraints.NotNull;

public record ReservationCreateRequest(
        @NotNull(message = "seatId is required")
        Long seatId,

        @NotNull(message = "userId is required")
        Long userId
) {
}
