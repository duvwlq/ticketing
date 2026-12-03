package com.stageflow.ticketing.feature.reservation.persistence;

import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationDetail;
import com.stageflow.ticketing.feature.reservation.ReservationDetailRepository;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("db")
public class JpaReservationDetailRepository implements ReservationDetailRepository {

    private final ReservationJpaRepository reservationJpaRepository;

    public JpaReservationDetailRepository(ReservationJpaRepository reservationJpaRepository) {
        this.reservationJpaRepository = reservationJpaRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ReservationDetail> findById(long reservationId) {
        return reservationJpaRepository.findDetailById(reservationId).map(row -> new ReservationDetail(
                new Reservation(
                        row.reservationId(),
                        row.userId(),
                        row.seatId(),
                        row.reservationStatus(),
                        row.reservedAt(),
                        row.expiresAt()
                ),
                row.seatStatus()
        ));
    }
}
