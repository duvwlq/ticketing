package com.stageflow.ticketing.config;

import com.stageflow.ticketing.domain.Event;
import com.stageflow.ticketing.domain.Schedule;
import com.stageflow.ticketing.domain.Seat;
import com.stageflow.ticketing.domain.SeatStatus;
import com.stageflow.ticketing.domain.User;
import com.stageflow.ticketing.repository.EventRepository;
import com.stageflow.ticketing.repository.ScheduleRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import com.stageflow.ticketing.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final ScheduleRepository scheduleRepository;
    private final SeatRepository seatRepository;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0 || eventRepository.count() > 0) {
            return;
        }

        userRepository.saveAll(List.of(
                new User("Demo User 1", "demo1@stageflow.com"),
                new User("Demo User 2", "demo2@stageflow.com"),
                new User("Demo User 3", "demo3@stageflow.com")
        ));

        Event event = new Event(
                "StageFlow Spring Concert",
                "Blue Square Hall",
                "A sample concert event for ticket reservation practice."
        );
        eventRepository.save(event);

        List<Schedule> schedules = List.of(
                new Schedule(event, LocalDateTime.of(2026, 4, 10, 19, 0)),
                new Schedule(event, LocalDateTime.of(2026, 4, 11, 14, 0)),
                new Schedule(event, LocalDateTime.of(2026, 4, 11, 19, 0))
        );
        scheduleRepository.saveAll(schedules);

        for (Schedule schedule : schedules) {
            List<Seat> seats = new ArrayList<>();
            for (int seatNumber = 1; seatNumber <= 50; seatNumber++) {
                seats.add(new Seat(
                        schedule,
                        String.format("A-%02d", seatNumber),
                        BigDecimal.valueOf(120000),
                        SeatStatus.AVAILABLE
                ));
            }
            seatRepository.saveAll(seats);
        }
    }
}
