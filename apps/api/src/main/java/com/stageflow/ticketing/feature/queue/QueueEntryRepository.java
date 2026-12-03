package com.stageflow.ticketing.feature.queue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface QueueEntryRepository {

    Optional<QueueEntry> createIfNoActiveEntry(QueueEntry entry, Instant now);

    Optional<QueueEntry> findByToken(String token);

    Optional<QueueEntry> findByTokenForUpdate(String token);

    List<QueueEntry> findWaitingByEventId(long eventId, Instant now, int limit);

    Optional<QueueEntry> changeStatus(String token, QueueEntryStatus expected, QueueEntryStatus target);
}
