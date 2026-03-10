package com.stageflow.ticketing.service;

import com.stageflow.ticketing.domain.reservation.Reservation;
import com.stageflow.ticketing.domain.reservation.ReservationStatus;
import com.stageflow.ticketing.domain.seat.Seat;
import com.stageflow.ticketing.domain.seat.SeatStatus;
import com.stageflow.ticketing.domain.user.User;
import com.stageflow.ticketing.repository.ReservationRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import com.stageflow.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ReservationService {

    private final UserRepository userRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;

    public Long reserve(Long userId, Long seatId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new IllegalArgumentException("좌석을 찾을 수 없습니다."));

        if (seat.getStatus() != SeatStatus.AVAILABLE) {
            throw new IllegalStateException("이미 예약된 좌석입니다.");
        }

        seat.reserve();

        Reservation reservation = new Reservation(ReservationStatus.PENDING, user, seat);
        Reservation savedReservation = reservationRepository.save(reservation);

        return savedReservation.getId();
    }
}