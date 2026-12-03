package com.stageflow.ticketing.feature.event.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "schedules")
public class ScheduleJpaEntity {

    @Id
    private Long id;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "booking_start_at", nullable = false)
    private Instant bookingStartAt;

    protected ScheduleJpaEntity() {
    }

    public Long getId() {
        return id;
    }

    public Long getEventId() {
        return eventId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getBookingStartAt() {
        return bookingStartAt;
    }
}
