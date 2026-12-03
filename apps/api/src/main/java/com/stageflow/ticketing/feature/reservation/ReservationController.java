package com.stageflow.ticketing.feature.reservation;

import com.stageflow.ticketing.common.security.TicketingPrincipal;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationCreationService reservationCreationService;
    private final ReservationTransitionService reservationTransitionService;
    private final ReservationQueryService reservationQueryService;

    public ReservationController(
            ReservationCreationService reservationCreationService,
            ReservationTransitionService reservationTransitionService,
            ReservationQueryService reservationQueryService
    ) {
        this.reservationCreationService = reservationCreationService;
        this.reservationTransitionService = reservationTransitionService;
        this.reservationQueryService = reservationQueryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationResponse create(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @RequestHeader(value = "X-Queue-Token", required = false) String queueToken,
            @Valid @RequestBody CreateReservationRequest request
    ) {
        Reservation reservation = reservationCreationService.create(
                queueToken,
                principal.userId(),
                request.seatId()
        );
        return ReservationResponse.from(reservation);
    }

    @GetMapping("/{reservationId}")
    public ReservationResponse findById(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @PathVariable @Positive long reservationId
    ) {
        ReservationDetail detail = reservationQueryService.findById(reservationId, principal.userId());
        return ReservationResponse.from(detail.reservation(), detail.seatStatus());
    }

    @PostMapping("/{reservationId}/cancel")
    public CancelReservationResponse cancel(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @PathVariable @Positive long reservationId
    ) {
        return CancelReservationResponse.from(
                reservationTransitionService.cancel(reservationId, principal.userId()));
    }

    public record CreateReservationRequest(
            @Positive long seatId
    ) {
    }

    public record ReservationResponse(
            long reservationId,
            long userId,
            long seatId,
            ReservationStatus status,
            SeatStatus seatStatus,
            Instant reservedAt,
            Instant expiresAt
    ) {
        static ReservationResponse from(Reservation reservation) {
            return from(reservation, SeatStatus.HELD);
        }

        static ReservationResponse from(Reservation reservation, SeatStatus seatStatus) {
            return new ReservationResponse(
                    reservation.id(),
                    reservation.userId(),
                    reservation.seatId(),
                    reservation.status(),
                    seatStatus,
                    reservation.reservedAt(),
                    reservation.expiresAt()
            );
        }
    }

    public record CancelReservationResponse(
            long reservationId,
            ReservationStatus status,
            SeatStatus seatStatus,
            Instant cancelledAt
    ) {
        static CancelReservationResponse from(ReservationTransitionService.TransitionResult result) {
            return new CancelReservationResponse(
                    result.reservation().id(),
                    result.reservation().status(),
                    result.seatStatus(),
                    result.transitionedAt()
            );
        }
    }
}
