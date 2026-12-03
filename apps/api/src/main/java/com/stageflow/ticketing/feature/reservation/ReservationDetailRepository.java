package com.stageflow.ticketing.feature.reservation;

import java.util.Optional;

public interface ReservationDetailRepository {

    Optional<ReservationDetail> findById(long reservationId);
}
