package com.stageflow.ticketing.feature.event.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleJpaRepository extends JpaRepository<ScheduleJpaEntity, Long> {

    List<ScheduleJpaEntity> findByEventIdOrderByIdAsc(long eventId);
}
