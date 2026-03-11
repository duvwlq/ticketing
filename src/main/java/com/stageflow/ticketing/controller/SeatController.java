package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.controller.dto.SeatResponse;
import com.stageflow.ticketing.domain.seat.Seat;
import com.stageflow.ticketing.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
public class SeatController {

    private final SeatRepository seatRepository;

    @GetMapping("/schedules/{scheduleId}/seats")
    public List<SeatResponse> getSeats(@PathVariable Long scheduleId) {
        return seatRepository.findByScheduleId(scheduleId)
                .stream()
                .map(SeatResponse::new)
                .collect(Collectors.toList());
    }
}