package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.dto.ReservationCreateRequest;
import com.stageflow.ticketing.dto.ReservationDetailResponse;
import com.stageflow.ticketing.dto.ReservationResponse;
import com.stageflow.ticketing.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Reservations", description = "Reservation lifecycle APIs")
@RestController
@RequestMapping("/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;

    @Operation(summary = "Create reservation")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationResponse createReservation(
            @Valid @RequestBody ReservationCreateRequest request,
            @RequestHeader(value = "X-Queue-Token", required = false) String queueToken
    ) {
        return reservationService.createReservation(request, queueToken);
    }

    @Operation(summary = "Confirm reservation")
    @PostMapping("/{reservationId}/confirm")
    public ReservationResponse confirmReservation(@PathVariable Long reservationId) {
        return reservationService.confirmPayment(reservationId);
    }

    @Operation(summary = "Simulate payment success")
    @PostMapping("/{reservationId}/payment-success")
    public ReservationResponse confirmPayment(@PathVariable Long reservationId) {
        return reservationService.confirmPayment(reservationId);
    }

    @Operation(summary = "Simulate payment failure")
    @PostMapping("/{reservationId}/payment-failure")
    public ReservationResponse failPayment(@PathVariable Long reservationId) {
        return reservationService.failPayment(reservationId);
    }

    @Operation(summary = "Get reservation detail")
    @GetMapping("/{reservationId}")
    public ReservationDetailResponse getReservationDetail(@PathVariable Long reservationId) {
        return reservationService.getReservationDetail(reservationId);
    }

    @Operation(summary = "Cancel reservation")
    @DeleteMapping("/{reservationId}")
    public ReservationResponse cancelReservation(@PathVariable Long reservationId) {
        return reservationService.cancelReservation(reservationId);
    }
}
