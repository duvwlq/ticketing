package com.stageflow.ticketing.feature.event;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class EventQueryService {

    private final EventRepository eventRepository;

    public EventQueryService(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    public List<Event> findAll() {
        return eventRepository.findAll();
    }

    public EventDetail findById(long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ApiException(ErrorCode.EVENT_NOT_FOUND));
        return new EventDetail(event, eventRepository.findSchedulesByEventId(eventId));
    }

    public record EventDetail(Event event, List<EventSchedule> schedules) {
    }
}
