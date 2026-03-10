package com.stageflow.ticketing.repository;

import com.stageflow.ticketing.domain.reservation.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
}