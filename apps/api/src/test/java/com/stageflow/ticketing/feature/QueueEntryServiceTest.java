package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.event.Event;
import com.stageflow.ticketing.feature.event.EventRepository;
import com.stageflow.ticketing.feature.queue.InMemoryQueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class QueueEntryServiceTest {

    @Test
    void expiresWaitingEntryAfterFifteenMinutes() {
        Instant enteredAt = Instant.parse("2026-07-01T10:00:00Z");
        EventRepository eventRepository = mock(EventRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        InMemoryQueueEntryRepository queueEntryRepository = new InMemoryQueueEntryRepository();
        when(eventRepository.findById(1L)).thenReturn(Optional.of(mock(Event.class)));
        when(userRepository.existsById(11L)).thenReturn(true);

        QueueEntryService entryService = new QueueEntryService(
                eventRepository,
                userRepository,
                queueEntryRepository,
                Clock.fixed(enteredAt, ZoneOffset.UTC)
        );
        QueueEntry created = entryService.enter(1L, 11L);

        QueueEntryService laterService = new QueueEntryService(
                eventRepository,
                userRepository,
                queueEntryRepository,
                Clock.fixed(enteredAt.plusSeconds(901), ZoneOffset.UTC)
        );

        assertThat(created.expiresAt()).isEqualTo(enteredAt.plusSeconds(900));
        assertThatThrownBy(() -> laterService.findByToken(created.token(), 12L))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.QUEUE_ENTRY_NOT_FOUND));
        assertThat(queueEntryRepository.findByToken(created.token()).orElseThrow().status())
                .isEqualTo(QueueEntryStatus.WAITING);
        assertThat(laterService.findByToken(created.token(), 11L).status()).isEqualTo(QueueEntryStatus.EXPIRED);
    }
}
