package com.stageflow.ticketing.feature.reservation;

public interface ReservationPaymentExpirationPolicy {

    boolean blocksExpiration(long reservationId);

    static ReservationPaymentExpirationPolicy none() {
        return reservationId -> false;
    }
}
