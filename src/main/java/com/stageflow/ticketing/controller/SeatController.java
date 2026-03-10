package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.domain.seat.Seat;
import com.stageflow.ticketing.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class SeatController {

    private final SeatRepository seatRepository;

    @GetMapping("/schedules/{scheduleId}/seats")
    public List<Seat> getSeats(@PathVariable Long scheduleId) {
        return seatRepository.findByScheduleId(scheduleId);
    }
}