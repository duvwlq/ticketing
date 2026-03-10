package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.controller.dto.ReservationRequest;
import com.stageflow.ticketing.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;

    @PostMapping("/reservations")
    public Map<String, Long> reserve(@RequestBody ReservationRequest request) {
        Long reservationId = reservationService.reserve(request.getUserId(), request.getSeatId());
        return Map.of("reservationId", reservationId);
    }
}