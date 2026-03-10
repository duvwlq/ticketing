package com.stageflow.ticketing.config;

import com.stageflow.ticketing.domain.event.Event;
import com.stageflow.ticketing.domain.reservation.Reservation;
import com.stageflow.ticketing.domain.reservation.ReservationStatus;
import com.stageflow.ticketing.domain.schedule.Schedule;
import com.stageflow.ticketing.domain.seat.Seat;
import com.stageflow.ticketing.domain.seat.SeatStatus;
import com.stageflow.ticketing.domain.user.User;
import com.stageflow.ticketing.repository.EventRepository;
import com.stageflow.ticketing.repository.ReservationRepository;
import com.stageflow.ticketing.repository.ScheduleRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import com.stageflow.ticketing.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class DataInitializer {

    private final EventRepository eventRepository;
    private final ScheduleRepository scheduleRepository;
    private final SeatRepository seatRepository;
    private final UserRepository userRepository;
    private final ReservationRepository reservationRepository;

    @PostConstruct
    public void init() {
        Event event = eventRepository.save(
                new Event("아이유 콘서트", "올림픽 체조경기장", "2026 투어 콘서트")
        );

        Schedule schedule = scheduleRepository.save(
                new Schedule(LocalDateTime.of(2026, 5, 1, 19, 0), event)
        );

        Seat seat1 = seatRepository.save(
                new Seat("A1", 150000, SeatStatus.AVAILABLE, schedule)
        );

        Seat seat2 = seatRepository.save(
                new Seat("A2", 150000, SeatStatus.SOLD, schedule)
        );

        User user = userRepository.save(
                new User("test@example.com", "거북이")
        );

        reservationRepository.save(
                new Reservation(ReservationStatus.CONFIRMED, user, seat2)
        );
    }
}