package com.stageflow.ticketing.feature.event.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "events")
public class EventJpaEntity {

    @Id
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String venue;

    @Column(name = "booking_open_at", nullable = false)
    private Instant bookingOpenAt;

    @Column(name = "booking_close_at", nullable = false)
    private Instant bookingCloseAt;

    protected EventJpaEntity() {
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getVenue() {
        return venue;
    }

    public Instant getBookingOpenAt() {
        return bookingOpenAt;
    }

    public Instant getBookingCloseAt() {
        return bookingCloseAt;
    }
}
