package com.stageflow.ticketing.service;

import com.stageflow.ticketing.domain.Event;
import com.stageflow.ticketing.dto.EventDetailResponse;
import com.stageflow.ticketing.dto.EventResponse;
import com.stageflow.ticketing.dto.ScheduleResponse;
import com.stageflow.ticketing.exception.ErrorCode;
import com.stageflow.ticketing.exception.StageFlowException;
import com.stageflow.ticketing.repository.EventRepository;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventService {

    private final EventRepository eventRepository;

    public List<EventResponse> getAllEvents() {
        return eventRepository.findAll().stream()
                .map(event -> new EventResponse(
                        event.getId(),
                        event.getTitle(),
                        event.getVenue(),
                        event.getDescription(),
                        event.getSchedules().stream()
                                .sorted(Comparator.comparing(schedule -> schedule.getStartAt()))
                                .map(schedule -> new EventResponse.ScheduleSummary(
                                        schedule.getId(),
                                        schedule.getStartAt()
                                ))
                                .toList()
                ))
                .toList();
    }

    public EventDetailResponse getEventDetail(Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new StageFlowException(ErrorCode.EVENT_NOT_FOUND));

        List<EventDetailResponse.ScheduleInfo> schedules = event.getSchedules().stream()
                .sorted(Comparator.comparing(schedule -> schedule.getStartAt()))
                .map(schedule -> new EventDetailResponse.ScheduleInfo(
                        schedule.getId(),
                        schedule.getStartAt()
                ))
                .toList();

        return new EventDetailResponse(
                event.getId(),
                event.getTitle(),
                event.getVenue(),
                event.getDescription(),
                schedules
        );
    }

    public List<ScheduleResponse> getSchedules(Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new StageFlowException(ErrorCode.EVENT_NOT_FOUND));

        return event.getSchedules().stream()
                .sorted(Comparator.comparing(schedule -> schedule.getStartAt()))
                .map(schedule -> new ScheduleResponse(
                        schedule.getId(),
                        schedule.getStartAt()
                ))
                .toList();
    }
}
