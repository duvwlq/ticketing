package com.stageflow.ticketing.feature.queue.persistence;

import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface QueueEntryJpaRepository extends JpaRepository<QueueEntryJpaEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from QueueEntryJpaEntity q where q.token = :token")
    Optional<QueueEntryJpaEntity> findByTokenForUpdate(@Param("token") String token);

    boolean existsByEventIdAndUserIdAndStatusIn(
            long eventId,
            long userId,
            Collection<QueueEntryStatus> statuses
    );

    @Query("select coalesce(max(q.position), 0) from QueueEntryJpaEntity q where q.eventId = :eventId")
    long findMaxPositionByEventId(@Param("eventId") long eventId);

    @Query(value = """
            select *
            from queue_entries
            where event_id = :eventId
              and status = 'WAITING'
              and expires_at >= :now
            order by position
            limit :limit
            for update skip locked
            """, nativeQuery = true)
    List<QueueEntryJpaEntity> findWaitingForAdmission(
            @Param("eventId") long eventId,
            @Param("now") Instant now,
            @Param("limit") int limit
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update QueueEntryJpaEntity q
            set q.status = com.stageflow.ticketing.feature.queue.QueueEntryStatus.EXPIRED
            where q.eventId = :eventId
              and q.status = com.stageflow.ticketing.feature.queue.QueueEntryStatus.WAITING
              and q.expiresAt < :now
            """)
    int expireWaitingBefore(@Param("eventId") long eventId, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update QueueEntryJpaEntity q
            set q.status = com.stageflow.ticketing.feature.queue.QueueEntryStatus.EXPIRED
            where q.eventId = :eventId
              and q.userId = :userId
              and q.status in :activeStatuses
              and q.expiresAt < :now
            """)
    int expireActiveEntry(
            @Param("eventId") long eventId,
            @Param("userId") long userId,
            @Param("activeStatuses") Collection<QueueEntryStatus> activeStatuses,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update QueueEntryJpaEntity q
            set q.status = :target
            where q.token = :token
              and q.status = :expected
            """)
    int changeStatus(
            @Param("token") String token,
            @Param("expected") QueueEntryStatus expected,
            @Param("target") QueueEntryStatus target
    );
}
