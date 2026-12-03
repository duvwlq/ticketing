package com.stageflow.ticketing.feature.event.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventJpaRepository extends JpaRepository<EventJpaEntity, Long> {

    List<EventJpaEntity> findAllByOrderByIdAsc();
}
