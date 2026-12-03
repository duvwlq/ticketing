package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.feature.event.InMemoryEventRepository;
import com.stageflow.ticketing.feature.queue.InMemoryQueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueAdmissionJob;
import com.stageflow.ticketing.feature.queue.QueueAdmissionService;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.user.InMemoryUserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class QueueAdmissionServiceTest {

    @Test
    void allowsWaitingEntriesInFifoOrderUpToLimit() {
        Instant now = Instant.parse("2026-07-01T10:01:00Z");
        Fixture fixture = fixture(now);
        QueueEntry first = fixture.queueEntryService().enter(1L, 11L);
        QueueEntry second = fixture.queueEntryService().enter(1L, 12L);
        QueueEntry third = fixture.queueEntryService().enter(1L, 13L);

        QueueAdmissionService.AdmissionResult result = fixture.admissionService().allowNext(1L, 2);

        assertThat(result.processedAt()).isEqualTo(now);
        assertThat(result.allowedTokens()).containsExactly(first.token(), second.token());
        assertThat(result.allowedCount()).isEqualTo(2);
        assertStatus(fixture.queueRepository(), first, QueueEntryStatus.ALLOWED);
        assertStatus(fixture.queueRepository(), second, QueueEntryStatus.ALLOWED);
        assertStatus(fixture.queueRepository(), third, QueueEntryStatus.WAITING);
        assertThat(fixture.queueRepository().findByToken(first.token()).orElseThrow().expiresAt())
                .isEqualTo(first.expiresAt());
    }

    @Test
    void expiresStaleEntriesAndAdmitsOnlyValidWaitingEntries() {
        Instant enteredAt = Instant.parse("2026-07-01T10:00:00Z");
        Fixture fixture = fixture(enteredAt);
        QueueEntry stale = fixture.queueEntryService().enter(1L, 11L);

        QueueAdmissionService laterService = new QueueAdmissionService(
                fixture.queueRepository(),
                fixture.eventRepository(),
                Clock.fixed(enteredAt.plusSeconds(901), ZoneOffset.UTC)
        );
        QueueAdmissionService.AdmissionResult result = laterService.allowNext(1L, 10);

        assertThat(result.allowedCount()).isZero();
        assertStatus(fixture.queueRepository(), stale, QueueEntryStatus.EXPIRED);
    }

    @Test
    void expiredEntriesDoNotConsumeAdmissionCapacity() {
        Instant now = Instant.parse("2026-07-01T10:20:00Z");
        InMemoryEventRepository eventRepository = new InMemoryEventRepository();
        InMemoryQueueEntryRepository queueRepository = new InMemoryQueueEntryRepository();
        QueueAdmissionService admissionService = new QueueAdmissionService(
                queueRepository, eventRepository, Clock.fixed(now, ZoneOffset.UTC));

        QueueEntry staleFirst = insertWaiting(queueRepository, "stale-1", 21L,
                now.minusSeconds(1_000), now.minusSeconds(100));
        QueueEntry staleSecond = insertWaiting(queueRepository, "stale-2", 22L,
                now.minusSeconds(999), now.minusSeconds(99));
        QueueEntry validFirst = insertWaiting(queueRepository, "valid-1", 23L,
                now.minusSeconds(10), now.plusSeconds(890));
        QueueEntry validSecond = insertWaiting(queueRepository, "valid-2", 24L,
                now.minusSeconds(9), now.plusSeconds(891));

        QueueAdmissionService.AdmissionResult result = admissionService.allowNext(1L, 2);

        assertThat(result.allowedTokens()).containsExactly(validFirst.token(), validSecond.token());
        assertThat(result.allowedCount()).isEqualTo(2);
        assertStatus(queueRepository, staleFirst, QueueEntryStatus.EXPIRED);
        assertStatus(queueRepository, staleSecond, QueueEntryStatus.EXPIRED);
        assertStatus(queueRepository, validFirst, QueueEntryStatus.ALLOWED);
        assertStatus(queueRepository, validSecond, QueueEntryStatus.ALLOWED);
    }

    @Test
    void manualJobUsesConfiguredBatchSize() {
        Fixture fixture = fixture(Instant.parse("2026-07-01T10:01:00Z"));
        QueueEntry first = fixture.queueEntryService().enter(1L, 11L);
        QueueEntry second = fixture.queueEntryService().enter(1L, 12L);
        QueueAdmissionJob job = new QueueAdmissionJob(fixture.admissionService(), 1);

        assertThat(job.run(1L).allowedTokens()).containsExactly(first.token());
        assertStatus(fixture.queueRepository(), second, QueueEntryStatus.WAITING);
    }

    private Fixture fixture(Instant now) {
        InMemoryEventRepository eventRepository = new InMemoryEventRepository();
        InMemoryUserRepository userRepository = new InMemoryUserRepository();
        InMemoryQueueEntryRepository queueRepository = new InMemoryQueueEntryRepository();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        QueueEntryService queueEntryService = new QueueEntryService(
                eventRepository, userRepository, queueRepository, clock);
        QueueAdmissionService admissionService = new QueueAdmissionService(
                queueRepository, eventRepository, clock);
        return new Fixture(eventRepository, queueRepository, queueEntryService, admissionService);
    }

    private QueueEntry insertWaiting(
            InMemoryQueueEntryRepository repository,
            String token,
            long userId,
            Instant enteredAt,
            Instant expiresAt
    ) {
        return repository.createIfNoActiveEntry(new QueueEntry(
                token,
                1L,
                userId,
                0L,
                QueueEntryStatus.WAITING,
                enteredAt,
                expiresAt
        ), enteredAt).orElseThrow();
    }

    private void assertStatus(
            InMemoryQueueEntryRepository repository,
            QueueEntry entry,
            QueueEntryStatus expected
    ) {
        assertThat(repository.findByToken(entry.token()).orElseThrow().status()).isEqualTo(expected);
    }

    private record Fixture(
            InMemoryEventRepository eventRepository,
            InMemoryQueueEntryRepository queueRepository,
            QueueEntryService queueEntryService,
            QueueAdmissionService admissionService
    ) {
    }
}
