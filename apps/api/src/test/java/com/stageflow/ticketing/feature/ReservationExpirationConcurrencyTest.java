package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.reservation.InMemoryReservationRepository;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationExpirationService;
import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import com.stageflow.ticketing.feature.reservation.ReservationTransitionService;
import com.stageflow.ticketing.feature.seat.InMemorySeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class ReservationExpirationConcurrencyTest {

    @Test
    void confirmAndExpirationCannotProduceMixedFinalState() throws Exception {
        Instant now = Instant.parse("2026-07-01T10:11:01Z");
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        InMemorySeatRepository seatRepository = new InMemorySeatRepository();
        InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();
        seatRepository.changeStatus(301L, SeatStatus.AVAILABLE, SeatStatus.HELD).orElseThrow();
        Reservation pending = reservationRepository.saveNew(new Reservation(
                0L,
                11L,
                301L,
                ReservationStatus.PENDING,
                now.minusSeconds(601),
                now.minusSeconds(1)
        ));
        ReservationTransitionService transitionService = new ReservationTransitionService(
                seatRepository, reservationRepository, clock);
        ReservationExpirationService expirationService = new ReservationExpirationService(
                seatRepository, reservationRepository, clock);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Object>> calls = List.of(
                    () -> confirmOrError(transitionService, pending.id()),
                    expirationService::expirePendingReservations
            );
            List<Object> results = executor.invokeAll(calls).stream().map(this::get).toList();

            ReservationStatus reservationStatus = reservationRepository.findById(pending.id()).orElseThrow().status();
            SeatStatus seatStatus = seatRepository.findById(301L).orElseThrow().status();
            assertThat(List.of(reservationStatus, seatStatus)).isIn(
                    List.of(ReservationStatus.CONFIRMED, SeatStatus.SOLD),
                    List.of(ReservationStatus.EXPIRED, SeatStatus.AVAILABLE)
            );

            ReservationExpirationService.ExpirationResult expirationResult = results.stream()
                    .filter(ReservationExpirationService.ExpirationResult.class::isInstance)
                    .map(ReservationExpirationService.ExpirationResult.class::cast)
                    .findFirst()
                    .orElseThrow();
            if (reservationStatus == ReservationStatus.CONFIRMED) {
                assertThat(expirationResult.expiredCount()).isZero();
            } else {
                assertThat(expirationResult.expiredReservationIds()).containsExactly(pending.id());
                assertThat(results).contains(ErrorCode.RESERVATION_NOT_CONFIRMABLE);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private Object confirmOrError(ReservationTransitionService service, long reservationId) {
        try {
            return service.confirm(reservationId, 11L);
        } catch (ApiException exception) {
            return exception.errorCode();
        }
    }

    private Object get(Future<Object> future) {
        try {
            return future.get();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
