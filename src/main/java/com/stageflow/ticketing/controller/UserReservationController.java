package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.dto.ReservationSummaryResponse;
import com.stageflow.ticketing.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Users", description = "User reservation lookup APIs")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserReservationController {

    private final ReservationService reservationService;

    @Operation(summary = "Get reservations for a user")
    @GetMapping("/{userId}/reservations")
    public List<ReservationSummaryResponse> getUserReservations(@PathVariable Long userId) {
        return reservationService.getUserReservations(userId);
    }
}