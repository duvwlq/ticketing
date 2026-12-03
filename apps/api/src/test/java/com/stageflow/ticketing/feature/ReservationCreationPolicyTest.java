package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.event.InMemoryEventRepository;
import com.stageflow.ticketing.feature.queue.InMemoryQueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.InMemoryReservationRepository;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import com.stageflow.ticketing.feature.seat.InMemorySeatRepository;
import com.stageflow.ticketing.feature.user.InMemoryUserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class ReservationCreationPolicyTest {

    private static final Instant NOW = Instant.parse("2026-07-01T10:01:00Z");

    @Test
    void rejectsQueueTokenSubjectMismatch() {
        Fixture fixture = fixture();
        QueueEntry allowed = fixture.createAllowedEntry(1L, 11L);

        assertError(ErrorCode.QUEUE_TOKEN_SUBJECT_MISMATCH,
                () -> fixture.reservationService().create(allowed.token(), 12L, 301L));
    }

    @Test
    void rejectsQueueEventMismatch() {
        Fixture fixture = fixture();
        QueueEntry eventTwoEntry = new QueueEntry(
                "event-two-token",
                2L,
                11L,
                0L,
                QueueEntryStatus.WAITING,
                NOW,
                NOW.plusSeconds(900)
        );
        QueueEntry waiting = fixture.queueRepository()
                .createIfNoActiveEntry(eventTwoEntry, NOW).orElseThrow();
        QueueEntry allowed = fixture.allow(waiting);

        assertError(ErrorCode.QUEUE_EVENT_MISMATCH,
                () -> fixture.reservationService().create(allowed.token(), 11L, 301L));
    }

    @Test
    void rejectsSecondPendingReservationForSameUser() {
        Fixture fixture = fixture();
        QueueEntry firstToken = fixture.createAllowedEntry(1L, 11L);
        fixture.reservationService().create(firstToken.token(), 11L, 301L);
        QueueEntry secondToken = fixture.createAllowedEntry(1L, 11L);

        assertError(ErrorCode.USER_PENDING_RESERVATION_LIMIT_EXCEEDED,
                () -> fixture.reservationService().create(secondToken.token(), 11L, 302L));
        assertThat(fixture.queueRepository().findByToken(secondToken.token()).orElseThrow().status())
                .isEqualTo(QueueEntryStatus.ALLOWED);
    }

    @Test
    void rejectsUnknownUserAndSeatWithoutChangingToken() {
        Fixture fixture = fixture();
        QueueEntry unknownUserToken = fixture.allow(fixture.queueRepository().createIfNoActiveEntry(
                new QueueEntry(
                        "unknown-user-token",
                        1L,
                        999L,
                        0L,
                        QueueEntryStatus.WAITING,
                        NOW,
                        NOW.plusSeconds(900)
                ),
                NOW
        ).orElseThrow());
        assertError(ErrorCode.USER_NOT_FOUND,
                () -> fixture.reservationService().create(unknownUserToken.token(), 999L, 301L));

        QueueEntry knownUserToken = fixture.createAllowedEntry(1L, 11L);
        assertError(ErrorCode.SEAT_NOT_FOUND,
                () -> fixture.reservationService().create(knownUserToken.token(), 11L, 999L));
        assertThat(fixture.queueRepository().findByToken(knownUserToken.token()).orElseThrow().status())
                .isEqualTo(QueueEntryStatus.ALLOWED);
    }

    private Fixture fixture() {
        InMemoryEventRepository eventRepository = new InMemoryEventRepository();
        InMemoryUserRepository userRepository = new InMemoryUserRepository();
        InMemoryQueueEntryRepository queueRepository = new InMemoryQueueEntryRepository();
        InMemorySeatRepository seatRepository = new InMemorySeatRepository();
        InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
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
        return new Fixture(queueRepository, queueService, reservationService);
    }

    private void assertError(ErrorCode expected, ThrowingCallable operation) {
        ApiException exception = catchThrowableOfType(operation, ApiException.class);
        assertThat(exception.errorCode()).isEqualTo(expected);
    }

    private record Fixture(
            InMemoryQueueEntryRepository queueRepository,
            QueueEntryService queueService,
            ReservationCreationService reservationService
    ) {
        QueueEntry createAllowedEntry(long eventId, long userId) {
            return allow(queueService.enter(eventId, userId));
        }

        QueueEntry allow(QueueEntry entry) {
            return queueRepository.changeStatus(
                    entry.token(),
                    QueueEntryStatus.WAITING,
                    QueueEntryStatus.ALLOWED
            ).orElseThrow();
        }
    }
}
