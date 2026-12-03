package com.stageflow.ticketing.feature.payment;

import java.util.function.Supplier;

public interface PaymentTransactionExecutor {

    <T> T execute(Supplier<T> operation);
}
