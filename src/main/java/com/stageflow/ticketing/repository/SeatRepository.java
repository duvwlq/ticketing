package com.stageflow.ticketing.repository;

import com.stageflow.ticketing.domain.Seat;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByScheduleIdOrderBySeatNumberAsc(Long scheduleId);

    @EntityGraph(attributePaths = {"schedule", "schedule.event"})
    Optional<Seat> findWithScheduleById(Long seatId);
}
