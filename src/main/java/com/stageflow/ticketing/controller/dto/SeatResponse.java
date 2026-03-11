package com.stageflow.ticketing.controller.dto;

import com.stageflow.ticketing.domain.seat.Seat;
import com.stageflow.ticketing.domain.seat.SeatStatus;

public class SeatResponse {
    private Long id;
    private String seatNumber;
    private Integer price;
    private SeatStatus status;

    public SeatResponse(Seat seat) {
        this.id = seat.getId();
        this.seatNumber = seat.getSeatNumber();
        this.price = seat.getPrice();
        this.status = seat.getStatus();
    }

    public Long getId() {
        return id;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public Integer getPrice() {
        return price;
    }

    public SeatStatus getStatus() {
        return status;
    }
}
