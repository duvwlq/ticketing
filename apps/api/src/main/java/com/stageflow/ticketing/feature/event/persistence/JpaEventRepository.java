package com.stageflow.ticketing.feature.event.persistence;

import com.stageflow.ticketing.feature.event.Event;
import com.stageflow.ticketing.feature.event.EventRepository;
import com.stageflow.ticketing.feature.event.EventSchedule;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("db")
@Transactional(readOnly = true)
public class JpaEventRepository implements EventRepository {

    private final EventJpaRepository eventJpaRepository;
    private final ScheduleJpaRepository scheduleJpaRepository;

    public JpaEventRepository(
            EventJpaRepository eventJpaRepository,
            ScheduleJpaRepository scheduleJpaRepository
    ) {
        this.eventJpaRepository = eventJpaRepository;
        this.scheduleJpaRepository = scheduleJpaRepository;
    }

    @Override
    public List<Event> findAll() {
        return eventJpaRepository.findAllByOrderByIdAsc().stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<Event> findById(long eventId) {
        return eventJpaRepository.findById(eventId).map(this::toDomain);
    }

    @Override
    public List<EventSchedule> findSchedulesByEventId(long eventId) {
        return scheduleJpaRepository.findByEventIdOrderByIdAsc(eventId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<EventSchedule> findScheduleById(long scheduleId) {
        return scheduleJpaRepository.findById(scheduleId).map(this::toDomain);
    }

    @Override
    public boolean existsScheduleById(long scheduleId) {
        return scheduleJpaRepository.existsById(scheduleId);
    }

    private Event toDomain(EventJpaEntity entity) {
        return new Event(
                entity.getId(),
                entity.getTitle(),
                entity.getVenue(),
                entity.getBookingOpenAt(),
                entity.getBookingCloseAt()
        );
    }

    private EventSchedule toDomain(ScheduleJpaEntity entity) {
        return new EventSchedule(
                entity.getId(),
                entity.getEventId(),
                entity.getStartsAt(),
                entity.getBookingStartAt()
        );
    }
}
