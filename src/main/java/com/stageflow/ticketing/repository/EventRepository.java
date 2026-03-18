package com.stageflow.ticketing.repository;

import com.stageflow.ticketing.domain.Event;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {

    @Override
    @EntityGraph(attributePaths = {"schedules"})
    List<Event> findAll();

    @EntityGraph(attributePaths = {"schedules"})
    Optional<Event> findById(Long eventId);
}
