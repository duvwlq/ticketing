package com.stageflow.ticketing.domain.reservation;

import com.stageflow.ticketing.domain.seat.Seat;
import com.stageflow.ticketing.domain.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@Entity
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private ReservationStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seat_id")
    private Seat seat;
    public Reservation(ReservationStatus status, User user, Seat seat) {
        this.status = status;
        this.user = user;
        this.seat = seat;
    }
}