package com.stageflow.ticketing.feature.seat.persistence;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatJpaRepository extends JpaRepository<SeatJpaEntity, Long> {

    List<SeatJpaEntity> findByScheduleIdOrderByIdAsc(long scheduleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SeatJpaEntity s where s.id = :seatId")
    Optional<SeatJpaEntity> findByIdForUpdate(@Param("seatId") long seatId);
}
