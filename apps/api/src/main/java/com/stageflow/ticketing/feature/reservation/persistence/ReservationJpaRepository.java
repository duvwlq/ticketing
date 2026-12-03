package com.stageflow.ticketing.feature.reservation.persistence;

import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationJpaRepository extends JpaRepository<ReservationJpaEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReservationJpaEntity r where r.id = :reservationId")
    Optional<ReservationJpaEntity> findByIdForUpdate(@Param("reservationId") long reservationId);

    @Query("""
            select new com.stageflow.ticketing.feature.reservation.persistence.ReservationDetailJpaRow(
                r.id, r.userId, r.seatId, r.status, r.reservedAt, r.expiresAt, s.status
            )
            from ReservationJpaEntity r, SeatJpaEntity s
            where r.id = :reservationId
              and s.id = r.seatId
            """)
    Optional<ReservationDetailJpaRow> findDetailById(@Param("reservationId") long reservationId);

    boolean existsByUserIdAndStatus(long userId, ReservationStatus status);

    List<ReservationJpaEntity> findByStatusAndExpiresAtBeforeOrderByIdAsc(
            ReservationStatus status,
            Instant now
    );

    @Query(value = """
            select *
            from reservations
            where status = 'PENDING'
              and expires_at < :now
            order by id
            limit :limit
            for update skip locked
            """, nativeQuery = true)
    List<ReservationJpaEntity> findPendingExpiringForUpdate(
            @Param("now") Instant now,
            @Param("limit") int limit
    );

    List<ReservationJpaEntity> findAllByOrderByIdAsc();
}
