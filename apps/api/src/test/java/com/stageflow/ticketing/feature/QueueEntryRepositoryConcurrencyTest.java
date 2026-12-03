package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.feature.queue.InMemoryQueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class QueueEntryRepositoryConcurrencyTest {

    @Test
    void startsPositionAtOneForEachEvent() {
        InMemoryQueueEntryRepository repository = new InMemoryQueueEntryRepository();
        Instant now = Instant.parse("2026-07-01T10:00:00Z");

        QueueEntry firstEvent = repository.createIfNoActiveEntry(new QueueEntry(
                "event-one-token",
                1L,
                11L,
                0L,
                QueueEntryStatus.WAITING,
                now,
                now.plusSeconds(900)
        ), now).orElseThrow();
        QueueEntry secondEvent = repository.createIfNoActiveEntry(new QueueEntry(
                "event-two-token",
                2L,
                11L,
                0L,
                QueueEntryStatus.WAITING,
                now,
                now.plusSeconds(900)
        ), now).orElseThrow();

        assertThat(firstEvent.position()).isEqualTo(1L);
        assertThat(secondEvent.position()).isEqualTo(1L);
    }

    @Test
    void createsOnlyOneActiveEntryForSameUserAndEvent() throws Exception {
        InMemoryQueueEntryRepository repository = new InMemoryQueueEntryRepository();
        Instant now = Instant.parse("2026-07-01T10:00:00Z");
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Optional<QueueEntry>>> requests = java.util.stream.IntStream.range(0, 20)
                    .mapToObj(index -> (Callable<Optional<QueueEntry>>) () ->
                            repository.createIfNoActiveEntry(new QueueEntry(
                                    "token-" + index,
                                    1L,
                                    11L,
                                    index + 1L,
                                    QueueEntryStatus.WAITING,
                                    now,
                                    now.plusSeconds(900)
                            ), now))
                    .toList();

            long createdCount = executor.invokeAll(requests).stream()
                    .filter(future -> {
                        try {
                            return future.get().isPresent();
                        } catch (Exception exception) {
                            throw new AssertionError(exception);
                        }
                    })
                    .count();

            assertThat(createdCount).isEqualTo(1L);

            QueueEntry nextEntry = repository.createIfNoActiveEntry(new QueueEntry(
                    "next-user-token",
                    1L,
                    12L,
                    0L,
                    QueueEntryStatus.WAITING,
                    now,
                    now.plusSeconds(900)
            ), now).orElseThrow();
            assertThat(nextEntry.position()).isEqualTo(2L);
        } finally {
            executor.shutdownNow();
        }
    }
}
