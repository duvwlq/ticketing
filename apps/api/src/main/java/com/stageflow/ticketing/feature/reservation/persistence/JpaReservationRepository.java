package com.stageflow.ticketing.feature.reservation.persistence;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("db")
public class JpaReservationRepository implements ReservationRepository {

    private final ReservationJpaRepository reservationJpaRepository;

    public JpaReservationRepository(ReservationJpaRepository reservationJpaRepository) {
        this.reservationJpaRepository = reservationJpaRepository;
    }

    @Override
    @Transactional
    public Reservation saveNew(Reservation reservation) {
        try {
            ReservationJpaEntity saved = reservationJpaRepository.saveAndFlush(new ReservationJpaEntity(
                    reservation.userId(),
                    reservation.seatId(),
                    reservation.status(),
                    reservation.reservedAt(),
                    reservation.expiresAt()
            ));
            return toDomain(saved);
        } catch (DataIntegrityViolationException exception) {
            throw mapConstraintViolation(exception);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Reservation> findById(long reservationId) {
        return reservationJpaRepository.findById(reservationId).map(this::toDomain);
    }

    @Override
    @Transactional
    public Optional<Reservation> findByIdForUpdate(long reservationId) {
        return reservationJpaRepository.findByIdForUpdate(reservationId).map(this::toDomain);
    }

    @Override
    @Transactional
    public Optional<Reservation> changeStatus(
            long reservationId,
            ReservationStatus expected,
            ReservationStatus target
    ) {
        return reservationJpaRepository.findById(reservationId)
                .filter(entity -> entity.getStatus() == expected)
                .map(entity -> {
                    entity.changeStatus(target);
                    return toDomain(entity);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsPendingByUserId(long userId) {
        return reservationJpaRepository.existsByUserIdAndStatus(userId, ReservationStatus.PENDING);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> findPendingExpiringBefore(Instant now) {
        return reservationJpaRepository.findByStatusAndExpiresAtBeforeOrderByIdAsc(
                        ReservationStatus.PENDING,
                        now
                ).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public List<Reservation> findPendingExpiringBeforeForUpdate(Instant now, int limit) {
        return reservationJpaRepository.findPendingExpiringForUpdate(now, limit).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> findAll() {
        return reservationJpaRepository.findAllByOrderByIdAsc().stream().map(this::toDomain).toList();
    }

    private Reservation toDomain(ReservationJpaEntity entity) {
        return new Reservation(
                entity.getId(),
                entity.getUserId(),
                entity.getSeatId(),
                entity.getStatus(),
                entity.getReservedAt(),
                entity.getExpiresAt()
        );
    }

    private RuntimeException mapConstraintViolation(DataIntegrityViolationException exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof ConstraintViolationException constraintViolation) {
                String name = constraintViolation.getConstraintName();
                if (name != null && name.endsWith("uq_pending_reservation_seat")) {
                    return new ApiException(ErrorCode.SEAT_NOT_RESERVABLE);
                }
                if (name != null && name.endsWith("uq_pending_reservation_user")) {
                    return new ApiException(ErrorCode.USER_PENDING_RESERVATION_LIMIT_EXCEEDED);
                }
                return exception;
            }
            cause = cause.getCause();
        }
        return exception;
    }
}
