package com.stageflow.ticketing.repository;

import com.stageflow.ticketing.domain.Reservation;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    @EntityGraph(attributePaths = {"user", "seat", "seat.schedule", "seat.schedule.event"})
    Optional<Reservation> findWithDetailsById(Long reservationId);

    @EntityGraph(attributePaths = {"seat", "seat.schedule", "seat.schedule.event"})
    List<Reservation> findByUserIdOrderByReservedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"seat"})
    List<Reservation> findByReservedAtBefore(LocalDateTime reservedAt);
}