package com.stageflow.ticketing.service;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ReservationExpirationScheduler {

    private final ReservationService reservationService;

    @Value("${app.reservation.expiration-minutes:10}")
    private long expirationMinutes;

    @Scheduled(fixedDelayString = "${app.reservation.expiration-check-delay-ms:60000}")
    public void expireReservations() {
        LocalDateTime cutoffTime = LocalDateTime.now().minusMinutes(expirationMinutes);
        reservationService.expireOldReservations(cutoffTime);
    }
}