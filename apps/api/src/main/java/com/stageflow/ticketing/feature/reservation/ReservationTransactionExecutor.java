package com.stageflow.ticketing.feature.reservation;

import java.util.function.Supplier;

public interface ReservationTransactionExecutor {

    <T> T execute(Supplier<T> operation);
}
