package com.stageflow.ticketing.feature.queue.persistence;

import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("db")
public class JpaQueueEntryRepository implements QueueEntryRepository {

    private static final List<QueueEntryStatus> ACTIVE_STATUSES =
            List.of(QueueEntryStatus.WAITING, QueueEntryStatus.ALLOWED);

    private final QueueEntryJpaRepository queueEntryJpaRepository;
    private final EntityManager entityManager;

    public JpaQueueEntryRepository(
            QueueEntryJpaRepository queueEntryJpaRepository,
            EntityManager entityManager
    ) {
        this.queueEntryJpaRepository = queueEntryJpaRepository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Optional<QueueEntry> createIfNoActiveEntry(QueueEntry entry, Instant now) {
        lockEvent(entry.eventId());
        queueEntryJpaRepository.expireActiveEntry(
                entry.eventId(), entry.userId(), ACTIVE_STATUSES, now);
        if (queueEntryJpaRepository.existsByEventIdAndUserIdAndStatusIn(
                entry.eventId(), entry.userId(), ACTIVE_STATUSES)) {
            return Optional.empty();
        }

        long nextPosition = queueEntryJpaRepository.findMaxPositionByEventId(entry.eventId()) + 1L;
        QueueEntryJpaEntity saved = queueEntryJpaRepository.saveAndFlush(new QueueEntryJpaEntity(
                entry.token(),
                entry.eventId(),
                entry.userId(),
                nextPosition,
                entry.status(),
                entry.enteredAt(),
                entry.expiresAt()
        ));
        return Optional.of(toDomain(saved));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QueueEntry> findByToken(String token) {
        return queueEntryJpaRepository.findById(token).map(this::toDomain);
    }

    @Override
    @Transactional
    public Optional<QueueEntry> findByTokenForUpdate(String token) {
        return queueEntryJpaRepository.findByTokenForUpdate(token).map(this::toDomain);
    }

    @Override
    @Transactional
    public List<QueueEntry> findWaitingByEventId(long eventId, Instant now, int limit) {
        lockEvent(eventId);
        queueEntryJpaRepository.expireWaitingBefore(eventId, now);
        return queueEntryJpaRepository.findWaitingForAdmission(eventId, now, limit).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public Optional<QueueEntry> changeStatus(
            String token,
            QueueEntryStatus expected,
            QueueEntryStatus target
    ) {
        if (queueEntryJpaRepository.changeStatus(token, expected, target) == 0) {
            return Optional.empty();
        }
        return queueEntryJpaRepository.findById(token).map(this::toDomain);
    }

    private void lockEvent(long eventId) {
        entityManager.createNativeQuery("select id from events where id = :eventId for update")
                .setParameter("eventId", eventId)
                .getSingleResult();
    }

    private QueueEntry toDomain(QueueEntryJpaEntity entity) {
        return new QueueEntry(
                entity.getToken(),
                entity.getEventId(),
                entity.getUserId(),
                entity.getPosition(),
                entity.getStatus(),
                entity.getEnteredAt(),
                entity.getExpiresAt()
        );
    }
}
