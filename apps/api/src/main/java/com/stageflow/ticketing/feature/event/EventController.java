package com.stageflow.ticketing.feature.event;

import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/events")
public class EventController {

    private final EventQueryService eventQueryService;

    public EventController(EventQueryService eventQueryService) {
        this.eventQueryService = eventQueryService;
    }

    @GetMapping
    public List<EventSummaryResponse> findAll() {
        return eventQueryService.findAll().stream().map(EventSummaryResponse::from).toList();
    }

    @GetMapping("/{eventId}")
    public EventDetailResponse findById(@PathVariable @Positive long eventId) {
        return EventDetailResponse.from(eventQueryService.findById(eventId));
    }

    public record EventSummaryResponse(
            long id,
            String title,
            String venue,
            Instant bookingOpenAt,
            Instant bookingCloseAt
    ) {
        static EventSummaryResponse from(Event event) {
            return new EventSummaryResponse(event.id(), event.title(), event.venue(),
                    event.bookingOpenAt(), event.bookingCloseAt());
        }
    }

    public record EventDetailResponse(
            long id,
            String title,
            String venue,
            Instant bookingOpenAt,
            Instant bookingCloseAt,
            List<ScheduleResponse> schedules
    ) {
        static EventDetailResponse from(EventQueryService.EventDetail detail) {
            Event event = detail.event();
            return new EventDetailResponse(event.id(), event.title(), event.venue(),
                    event.bookingOpenAt(), event.bookingCloseAt(),
                    detail.schedules().stream().map(ScheduleResponse::from).toList());
        }
    }

    public record ScheduleResponse(long id, Instant startsAt, Instant bookingStartAt) {
        static ScheduleResponse from(EventSchedule schedule) {
            return new ScheduleResponse(schedule.id(), schedule.startsAt(), schedule.bookingStartAt());
        }
    }
}
