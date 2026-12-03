package com.stageflow.ticketing.feature.reservation;

import org.springframework.stereotype.Component;

@Component
public class ReservationExpirationJob {

    private final ReservationExpirationService reservationExpirationService;

    public ReservationExpirationJob(ReservationExpirationService reservationExpirationService) {
        this.reservationExpirationService = reservationExpirationService;
    }

    public ReservationExpirationService.ExpirationResult run() {
        return reservationExpirationService.expirePendingReservations();
    }
}
