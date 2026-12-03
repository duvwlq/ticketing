package com.stageflow.ticketing.feature.reservation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository {

    Reservation saveNew(Reservation reservation);

    Optional<Reservation> findById(long reservationId);

    Optional<Reservation> findByIdForUpdate(long reservationId);

    Optional<Reservation> changeStatus(
            long reservationId,
            ReservationStatus expected,
            ReservationStatus target
    );

    boolean existsPendingByUserId(long userId);

    List<Reservation> findPendingExpiringBefore(Instant now);

    List<Reservation> findPendingExpiringBeforeForUpdate(Instant now, int limit);

    List<Reservation> findAll();
}
