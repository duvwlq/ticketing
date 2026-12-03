package com.stageflow.ticketing.feature.seat;

import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/schedules/{scheduleId}/seats")
public class SeatController {

    private final SeatQueryService seatQueryService;

    public SeatController(SeatQueryService seatQueryService) {
        this.seatQueryService = seatQueryService;
    }

    @GetMapping
    public List<SeatResponse> findByScheduleId(@PathVariable @Positive long scheduleId) {
        return seatQueryService.findByScheduleId(scheduleId).stream().map(SeatResponse::from).toList();
    }

    public record SeatResponse(
            long id,
            String seatNumber,
            String grade,
            long price,
            SeatStatus status
    ) {
        static SeatResponse from(Seat seat) {
            return new SeatResponse(seat.id(), seat.seatNumber(), seat.grade(), seat.price(), seat.status());
        }
    }
}
