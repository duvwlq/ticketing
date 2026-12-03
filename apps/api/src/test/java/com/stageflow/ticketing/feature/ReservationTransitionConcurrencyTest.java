package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.reservation.InMemoryReservationRepository;
import com.stageflow.ticketing.feature.reservation.Reservation;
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

class ReservationTransitionConcurrencyTest {

    @Test
    void rejectsConfirmationAfterExpirationWithoutChangingState() {
        Instant now = Instant.parse("2026-07-01T10:11:01Z");
        InMemorySeatRepository seatRepository = new InMemorySeatRepository();
        InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();
        Reservation pending = savePendingReservation(
                seatRepository, reservationRepository, now.minusSeconds(601), now.minusSeconds(1));
        ReservationTransitionService service = transitionService(seatRepository, reservationRepository, now);

        ApiException exception = catchThrowableOfType(() -> service.confirm(pending.id(), 11L), ApiException.class);

        assertThat(exception.errorCode()).isEqualTo(ErrorCode.RESERVATION_NOT_CONFIRMABLE);
        assertState(reservationRepository, seatRepository, pending.id(), ReservationStatus.PENDING, SeatStatus.HELD);
    }

    @Test
    void allowsConfirmationAtExactExpirationBoundary() {
        Instant now = Instant.parse("2026-07-01T10:11:00Z");
        InMemorySeatRepository seatRepository = new InMemorySeatRepository();
        InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();
        Reservation pending = savePendingReservation(
                seatRepository, reservationRepository, now.minusSeconds(600), now);
        ReservationTransitionService service = transitionService(seatRepository, reservationRepository, now);

        service.confirm(pending.id(), 11L);

        assertState(reservationRepository, seatRepository, pending.id(),
                ReservationStatus.CONFIRMED, SeatStatus.SOLD);
    }

    @Test
    void confirmAndCancelCannotProduceMixedFinalState() throws Exception {
        Instant now = Instant.parse("2026-07-01T10:05:00Z");
        InMemorySeatRepository seatRepository = new InMemorySeatRepository();
        InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();
        seatRepository.changeStatus(301L, SeatStatus.AVAILABLE, SeatStatus.HELD).orElseThrow();
        Reservation pending = reservationRepository.saveNew(new Reservation(
                0L,
                11L,
                301L,
                ReservationStatus.PENDING,
                now.minusSeconds(240),
                now.plusSeconds(360)
        ));
        ReservationTransitionService service = new ReservationTransitionService(
                seatRepository,
                reservationRepository,
                Clock.fixed(now, ZoneOffset.UTC)
        );

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Object>> calls = List.of(
                    () -> transitionOrError(() -> service.confirm(pending.id(), 11L)),
                    () -> transitionOrError(() -> service.cancel(pending.id(), 11L))
            );
            List<Object> results = executor.invokeAll(calls).stream().map(this::get).toList();

            assertThat(results).filteredOn(ReservationTransitionService.TransitionResult.class::isInstance)
                    .hasSize(1);
            assertThat(results).filteredOn(ErrorCode.class::isInstance).hasSize(1);

            ReservationStatus reservationStatus = reservationRepository.findById(pending.id()).orElseThrow().status();
            SeatStatus seatStatus = seatRepository.findById(301L).orElseThrow().status();
            assertThat(List.of(reservationStatus, seatStatus)).isIn(
                    List.of(ReservationStatus.CONFIRMED, SeatStatus.SOLD),
                    List.of(ReservationStatus.CANCELLED, SeatStatus.AVAILABLE)
            );
            ReservationTransitionService.TransitionResult success = results.stream()
                    .filter(ReservationTransitionService.TransitionResult.class::isInstance)
                    .map(ReservationTransitionService.TransitionResult.class::cast)
                    .findFirst()
                    .orElseThrow();
            assertThat(success.transitionedAt()).isEqualTo(now);
        } finally {
            executor.shutdownNow();
        }
    }

    private Object transitionOrError(Callable<ReservationTransitionService.TransitionResult> transition) {
        try {
            return transition.call();
        } catch (ApiException exception) {
            return exception.errorCode();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private Reservation savePendingReservation(
            InMemorySeatRepository seatRepository,
            InMemoryReservationRepository reservationRepository,
            Instant reservedAt,
            Instant expiresAt
    ) {
        seatRepository.changeStatus(301L, SeatStatus.AVAILABLE, SeatStatus.HELD).orElseThrow();
        return reservationRepository.saveNew(new Reservation(
                0L, 11L, 301L, ReservationStatus.PENDING, reservedAt, expiresAt));
    }

    private ReservationTransitionService transitionService(
            InMemorySeatRepository seatRepository,
            InMemoryReservationRepository reservationRepository,
            Instant now
    ) {
        return new ReservationTransitionService(
                seatRepository, reservationRepository, Clock.fixed(now, ZoneOffset.UTC));
    }

    private void assertState(
            InMemoryReservationRepository reservationRepository,
            InMemorySeatRepository seatRepository,
            long reservationId,
            ReservationStatus reservationStatus,
            SeatStatus seatStatus
    ) {
        assertThat(reservationRepository.findById(reservationId).orElseThrow().status())
                .isEqualTo(reservationStatus);
        assertThat(seatRepository.findById(301L).orElseThrow().status()).isEqualTo(seatStatus);
    }

    private Object get(Future<Object> future) {
        try {
            return future.get();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
