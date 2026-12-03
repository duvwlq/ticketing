package com.stageflow.ticketing.feature.reservation;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.context.annotation.Profile;

@Repository
@Profile("memory")
public class InMemoryReservationRepository implements ReservationRepository {

    private final Map<Long, Reservation> reservations = new LinkedHashMap<>();
    private long nextId = 901L;

    @Override
    public synchronized Reservation saveNew(Reservation reservation) {
        Reservation saved = new Reservation(
                nextId++,
                reservation.userId(),
                reservation.seatId(),
                reservation.status(),
                reservation.reservedAt(),
                reservation.expiresAt()
        );
        reservations.put(saved.id(), saved);
        return saved;
    }

    @Override
    public synchronized Optional<Reservation> findById(long reservationId) {
        return Optional.ofNullable(reservations.get(reservationId));
    }

    @Override
    public synchronized Optional<Reservation> findByIdForUpdate(long reservationId) {
        return findById(reservationId);
    }

    @Override
    public synchronized Optional<Reservation> changeStatus(
            long reservationId,
            ReservationStatus expected,
            ReservationStatus target
    ) {
        Reservation current = reservations.get(reservationId);
        if (current == null || current.status() != expected) {
            return Optional.empty();
        }
        Reservation updated = current.withStatus(target);
        reservations.put(reservationId, updated);
        return Optional.of(updated);
    }

    @Override
    public synchronized boolean existsPendingByUserId(long userId) {
        return reservations.values().stream().anyMatch(reservation ->
                reservation.userId() == userId && reservation.status() == ReservationStatus.PENDING);
    }

    @Override
    public synchronized List<Reservation> findPendingExpiringBefore(Instant now) {
        return reservations.values().stream()
                .filter(reservation -> reservation.status() == ReservationStatus.PENDING)
                .filter(reservation -> reservation.expiresAt().isBefore(now))
                .toList();
    }

    @Override
    public synchronized List<Reservation> findPendingExpiringBeforeForUpdate(Instant now, int limit) {
        return findPendingExpiringBefore(now).stream().limit(limit).toList();
    }

    @Override
    public synchronized List<Reservation> findAll() {
        return List.copyOf(reservations.values());
    }
}
