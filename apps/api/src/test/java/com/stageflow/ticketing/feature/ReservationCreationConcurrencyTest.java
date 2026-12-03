package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.event.InMemoryEventRepository;
import com.stageflow.ticketing.feature.queue.InMemoryQueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.InMemoryReservationRepository;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import com.stageflow.ticketing.feature.seat.InMemorySeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import com.stageflow.ticketing.feature.user.InMemoryUserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class ReservationCreationConcurrencyTest {

    @Test
    void allowsExactlyOneReservationForCompetingSeatRequests() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-07-01T10:01:00Z"), ZoneOffset.UTC);
        InMemoryEventRepository eventRepository = new InMemoryEventRepository();
        InMemoryUserRepository userRepository = new InMemoryUserRepository();
        InMemoryQueueEntryRepository queueRepository = new InMemoryQueueEntryRepository();
        InMemorySeatRepository seatRepository = new InMemorySeatRepository();
        InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();
        QueueEntryService queueService = new QueueEntryService(
                eventRepository, userRepository, queueRepository, clock);
        ReservationCreationService reservationService = new ReservationCreationService(
                queueRepository,
                seatRepository,
                reservationRepository,
                eventRepository,
                userRepository,
                clock
        );

        QueueEntry user11 = allow(queueService.enter(1L, 11L), queueRepository);
        QueueEntry user12 = allow(queueService.enter(1L, 12L), queueRepository);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Object>> requests = List.of(
                    () -> createOrReturnError(reservationService, user11.token(), 11L),
                    () -> createOrReturnError(reservationService, user12.token(), 12L)
            );
            List<Object> results = executor.invokeAll(requests).stream().map(this::get).toList();

            assertThat(results).filteredOn(Reservation.class::isInstance).hasSize(1);
            assertThat(results).filteredOn(result -> result == ErrorCode.SEAT_NOT_RESERVABLE).hasSize(1);
            assertThat(reservationRepository.findAll()).hasSize(1);
            Reservation saved = reservationRepository.findAll().get(0);
            assertThat(saved.reservedAt()).isEqualTo(Instant.parse("2026-07-01T10:01:00Z"));
            assertThat(saved.expiresAt()).isEqualTo(Instant.parse("2026-07-01T10:11:00Z"));
            assertThat(seatRepository.findById(301L).orElseThrow().status()).isEqualTo(SeatStatus.HELD);
            assertThat(List.of(
                    queueRepository.findByToken(user11.token()).orElseThrow().status(),
                    queueRepository.findByToken(user12.token()).orElseThrow().status()
            )).containsExactlyInAnyOrder(QueueEntryStatus.CONSUMED, QueueEntryStatus.ALLOWED);
        } finally {
            executor.shutdownNow();
        }
    }

    private QueueEntry allow(QueueEntry entry, InMemoryQueueEntryRepository repository) {
        return repository.changeStatus(entry.token(), QueueEntryStatus.WAITING, QueueEntryStatus.ALLOWED)
                .orElseThrow();
    }

    private Object createOrReturnError(ReservationCreationService service, String token, long userId) {
        try {
            return service.create(token, userId, 301L);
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
