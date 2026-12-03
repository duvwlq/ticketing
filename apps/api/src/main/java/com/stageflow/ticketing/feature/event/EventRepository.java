package com.stageflow.ticketing.feature.event;

import java.util.List;
import java.util.Optional;

public interface EventRepository {

    List<Event> findAll();

    Optional<Event> findById(long eventId);

    List<EventSchedule> findSchedulesByEventId(long eventId);

    Optional<EventSchedule> findScheduleById(long scheduleId);

    boolean existsScheduleById(long scheduleId);
}
