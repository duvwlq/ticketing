package com.stageflow.ticketing.feature.event;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.context.annotation.Profile;

@Repository
@Profile("memory")
public class InMemoryEventRepository implements EventRepository {

    private final List<Event> events = List.of(new Event(
            1L,
            "StageFlow Live",
            "Seoul Arena",
            Instant.parse("2026-07-01T10:00:00Z"),
            Instant.parse("2026-07-05T10:00:00Z")
    ));

    private final List<EventSchedule> schedules = List.of(new EventSchedule(
            101L,
            1L,
            Instant.parse("2026-07-01T19:00:00Z"),
            Instant.parse("2026-07-01T10:00:00Z")
    ));

    @Override
    public List<Event> findAll() {
        return events;
    }

    @Override
    public Optional<Event> findById(long eventId) {
        return events.stream().filter(event -> event.id() == eventId).findFirst();
    }

    @Override
    public List<EventSchedule> findSchedulesByEventId(long eventId) {
        return schedules.stream().filter(schedule -> schedule.eventId() == eventId).toList();
    }

    @Override
    public Optional<EventSchedule> findScheduleById(long scheduleId) {
        return schedules.stream().filter(schedule -> schedule.id() == scheduleId).findFirst();
    }

    @Override
    public boolean existsScheduleById(long scheduleId) {
        return schedules.stream().anyMatch(schedule -> schedule.id() == scheduleId);
    }
}
