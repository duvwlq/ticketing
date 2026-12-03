package com.stageflow.ticketing.feature.queue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.context.annotation.Profile;

@Repository
@Profile("memory")
public class InMemoryQueueEntryRepository implements QueueEntryRepository {

    private final Map<String, QueueEntry> entries = new HashMap<>();
    private final Map<Long, Long> nextPositionByEventId = new HashMap<>();

    @Override
    public synchronized Optional<QueueEntry> createIfNoActiveEntry(QueueEntry entry, Instant now) {
        expireActiveEntries(now);
        boolean duplicate = entries.values().stream().anyMatch(existing ->
                existing.eventId() == entry.eventId()
                        && existing.userId() == entry.userId()
                        && existing.status().isActive());
        if (duplicate) {
            return Optional.empty();
        }
        long nextPosition = nextPositionByEventId.getOrDefault(entry.eventId(), 1L);
        QueueEntry positionedEntry = entry.withPosition(nextPosition);
        nextPositionByEventId.put(entry.eventId(), nextPosition + 1L);
        entries.put(positionedEntry.token(), positionedEntry);
        return Optional.of(positionedEntry);
    }

    @Override
    public synchronized Optional<QueueEntry> findByToken(String token) {
        return Optional.ofNullable(entries.get(token));
    }

    @Override
    public synchronized Optional<QueueEntry> findByTokenForUpdate(String token) {
        return findByToken(token);
    }

    @Override
    public synchronized List<QueueEntry> findWaitingByEventId(long eventId, Instant now, int limit) {
        entries.replaceAll((token, entry) ->
                entry.eventId() == eventId
                        && entry.status() == QueueEntryStatus.WAITING
                        && entry.isExpiredAt(now)
                        ? entry.withStatus(QueueEntryStatus.EXPIRED)
                        : entry);
        return entries.values().stream()
                .filter(entry -> entry.eventId() == eventId)
                .filter(entry -> entry.status() == QueueEntryStatus.WAITING)
                .sorted(java.util.Comparator.comparingLong(QueueEntry::position))
                .limit(limit)
                .toList();
    }

    @Override
    public synchronized Optional<QueueEntry> changeStatus(
            String token,
            QueueEntryStatus expected,
            QueueEntryStatus target
    ) {
        QueueEntry current = entries.get(token);
        if (current == null || current.status() != expected) {
            return Optional.empty();
        }
        QueueEntry updated = current.withStatus(target);
        entries.put(token, updated);
        return Optional.of(updated);
    }

    private void expireActiveEntries(Instant now) {
        entries.replaceAll((token, entry) ->
                entry.isExpiredAt(now) ? entry.withStatus(QueueEntryStatus.EXPIRED) : entry);
    }
}
