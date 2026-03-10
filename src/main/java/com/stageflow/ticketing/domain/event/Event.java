package com.stageflow.ticketing.domain.event;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@Entity

public class Event {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private String venue;
    private String description;
    public Event(String title, String venue, String description) {
        this.title = title;
        this.venue = venue;
        this.description = description;
    }
}
