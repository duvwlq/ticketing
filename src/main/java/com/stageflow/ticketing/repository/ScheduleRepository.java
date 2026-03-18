package com.stageflow.ticketing.repository;

import com.stageflow.ticketing.domain.Schedule;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleRepository extends JpaRepository<Schedule, Long> {
}
