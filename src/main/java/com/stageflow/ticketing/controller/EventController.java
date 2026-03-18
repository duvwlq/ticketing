package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.dto.EventDetailResponse;
import com.stageflow.ticketing.dto.EventResponse;
import com.stageflow.ticketing.dto.ScheduleResponse;
import com.stageflow.ticketing.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Events", description = "Event and schedule lookup APIs")
@RestController
@RequestMapping("/events")
@RequiredArgsConstructor
public class EventController {

    private final EventService eventService;

    @Operation(summary = "Get all events")
    @GetMapping
    public List<EventResponse> getEvents() {
        return eventService.getAllEvents();
    }

    @Operation(summary = "Get event detail")
    @GetMapping("/{eventId}")
    public EventDetailResponse getEventDetail(@PathVariable Long eventId) {
        return eventService.getEventDetail(eventId);
    }

    @Operation(summary = "Get schedules for an event")
    @GetMapping("/{eventId}/schedules")
    public List<ScheduleResponse> getSchedules(@PathVariable Long eventId) {
        return eventService.getSchedules(eventId);
    }
}