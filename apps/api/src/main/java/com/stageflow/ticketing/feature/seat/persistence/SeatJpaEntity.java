package com.stageflow.ticketing.feature.seat.persistence;

import com.stageflow.ticketing.feature.seat.SeatStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "seats")
public class SeatJpaEntity {

    @Id
    private Long id;

    @Column(name = "schedule_id", nullable = false)
    private Long scheduleId;

    @Column(name = "seat_number", nullable = false)
    private String seatNumber;

    @Column(nullable = false)
    private String grade;

    @Column(nullable = false)
    private Long price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SeatStatus status;

    protected SeatJpaEntity() {
    }

    public Long getId() {
        return id;
    }

    public Long getScheduleId() {
        return scheduleId;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public String getGrade() {
        return grade;
    }

    public Long getPrice() {
        return price;
    }

    public SeatStatus getStatus() {
        return status;
    }

    public void changeStatus(SeatStatus status) {
        this.status = status;
    }
}
