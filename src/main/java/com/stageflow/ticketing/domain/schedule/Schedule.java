package com.stageflow.ticketing.domain.schedule;

import com.stageflow.ticketing.domain.event.Event;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;


import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@Entity
public class Schedule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime showTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private Event event;
    public Schedule(LocalDateTime showTime, Event event) {
        this.showTime = showTime;
        this.event = event;
    }
}
