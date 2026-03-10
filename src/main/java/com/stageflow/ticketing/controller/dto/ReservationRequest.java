package com.stageflow.ticketing.controller.dto;

public class ReservationRequest {

    private Long userId;
    private Long seatId;

    public Long getUserId() {
        return userId;
    }

    public Long getSeatId() {
        return seatId;
    }
}