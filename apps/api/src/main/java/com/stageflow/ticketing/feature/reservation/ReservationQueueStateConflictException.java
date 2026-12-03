package com.stageflow.ticketing.feature.reservation;

public final class ReservationQueueStateConflictException extends IllegalStateException {

    public ReservationQueueStateConflictException() {
        super("Queue entry changed during reservation transaction");
    }
}
