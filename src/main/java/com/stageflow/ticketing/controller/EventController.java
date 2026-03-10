package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.domain.event.Event;
import com.stageflow.ticketing.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class EventController {

    private final EventRepository eventRepository;

    @GetMapping("/events")
    public List<Event> getEvents() {
        return eventRepository.findAll();
    }
}