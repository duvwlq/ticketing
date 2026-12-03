package com.stageflow.ticketing.feature.reservation;

import com.stageflow.ticketing.feature.seat.Seat;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("memory")
public class InMemoryReservationDetailRepository implements ReservationDetailRepository {

    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;

    public InMemoryReservationDetailRepository(
            SeatRepository seatRepository,
            ReservationRepository reservationRepository
    ) {
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
    }

    @Override
    public Optional<ReservationDetail> findById(long reservationId) {
        synchronized (seatRepository) {
            synchronized (reservationRepository) {
                return reservationRepository.findById(reservationId).map(reservation -> {
                    Seat seat = seatRepository.findById(reservation.seatId())
                            .orElseThrow(() -> new IllegalStateException("Reserved seat does not exist"));
                    return new ReservationDetail(reservation, seat.status());
                });
            }
        }
    }
}
