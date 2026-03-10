package com.stageflow.ticketing.repository;

import com.stageflow.ticketing.domain.event.Event;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {
}