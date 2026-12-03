package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.feature.reservation.InMemoryReservationRepository;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationExpirationJob;
import com.stageflow.ticketing.feature.reservation.ReservationExpirationService;
import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import com.stageflow.ticketing.feature.seat.InMemorySeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ReservationExpirationServiceTest {

    @Test
    void expiresOnlyPendingReservationsStrictlyBeforeNow() {
        Instant now = Instant.parse("2026-07-01T10:11:00Z");
        InMemorySeatRepository seatRepository = new InMemorySeatRepository();
        InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();

        Reservation expiredTarget = saveReservation(
                reservationRepository, seatRepository, 11L, 301L,
                ReservationStatus.PENDING, SeatStatus.HELD, now.minusSeconds(1));
        Reservation boundaryTarget = saveReservation(
                reservationRepository, seatRepository, 12L, 302L,
                ReservationStatus.PENDING, SeatStatus.HELD, now);
        Reservation confirmed = saveReservation(
                reservationRepository, seatRepository, 13L, 303L,
                ReservationStatus.CONFIRMED, SeatStatus.SOLD, now.minusSeconds(60));

        ReservationExpirationService service = new ReservationExpirationService(
                seatRepository,
                reservationRepository,
                Clock.fixed(now, ZoneOffset.UTC)
        );
        ReservationExpirationService.ExpirationResult result = new ReservationExpirationJob(service).run();

        assertThat(result.processedAt()).isEqualTo(now);
        assertThat(result.expiredReservationIds()).containsExactly(expiredTarget.id());
        assertThat(result.expiredCount()).isEqualTo(1);
        assertState(reservationRepository, seatRepository, expiredTarget.id(), 301L,
                ReservationStatus.EXPIRED, SeatStatus.AVAILABLE);
        assertState(reservationRepository, seatRepository, boundaryTarget.id(), 302L,
                ReservationStatus.PENDING, SeatStatus.HELD);
        assertState(reservationRepository, seatRepository, confirmed.id(), 303L,
                ReservationStatus.CONFIRMED, SeatStatus.SOLD);
    }

    @Test
    void expirationIsIdempotent() {
        Instant now = Instant.parse("2026-07-01T10:11:00Z");
        InMemorySeatRepository seatRepository = new InMemorySeatRepository();
        InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();
        saveReservation(
                reservationRepository, seatRepository, 11L, 301L,
                ReservationStatus.PENDING, SeatStatus.HELD, now.minusSeconds(1));
        ReservationExpirationService service = new ReservationExpirationService(
                seatRepository,
                reservationRepository,
                Clock.fixed(now, ZoneOffset.UTC)
        );

        assertThat(service.expirePendingReservations().expiredCount()).isEqualTo(1);
        assertThat(service.expirePendingReservations().expiredCount()).isZero();
    }

    private Reservation saveReservation(
            InMemoryReservationRepository reservationRepository,
            InMemorySeatRepository seatRepository,
            long userId,
            long seatId,
            ReservationStatus reservationStatus,
            SeatStatus seatStatus,
            Instant expiresAt
    ) {
        seatRepository.changeStatus(seatId, SeatStatus.AVAILABLE, SeatStatus.HELD).orElseThrow();
        if (seatStatus == SeatStatus.SOLD) {
            seatRepository.changeStatus(seatId, SeatStatus.HELD, SeatStatus.SOLD).orElseThrow();
        }
        return reservationRepository.saveNew(new Reservation(
                0L,
                userId,
                seatId,
                reservationStatus,
                expiresAt.minusSeconds(600),
                expiresAt
        ));
    }

    private void assertState(
            InMemoryReservationRepository reservationRepository,
            InMemorySeatRepository seatRepository,
            long reservationId,
            long seatId,
            ReservationStatus reservationStatus,
            SeatStatus seatStatus
    ) {
        assertThat(reservationRepository.findById(reservationId).orElseThrow().status())
                .isEqualTo(reservationStatus);
        assertThat(seatRepository.findById(seatId).orElseThrow().status()).isEqualTo(seatStatus);
    }
}
