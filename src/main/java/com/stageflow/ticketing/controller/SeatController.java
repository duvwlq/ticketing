package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.dto.SeatResponse;
import com.stageflow.ticketing.service.SeatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Seats", description = "Seat lookup APIs")
@RestController
@RequestMapping("/schedules")
@RequiredArgsConstructor
public class SeatController {

    private final SeatService seatService;

    @Operation(summary = "Get seats for a schedule")
    @GetMapping("/{scheduleId}/seats")
    public List<SeatResponse> getSeats(@PathVariable Long scheduleId) {
        return seatService.getSeatsByScheduleId(scheduleId);
    }
}