package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.observability.SafeObservation;
import io.micrometer.observation.ObservationRegistry;
import java.util.function.Supplier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("db")
public class JdbcPaymentTransactionExecutor implements PaymentTransactionExecutor {

    private final ObservationRegistry observationRegistry;

    public JdbcPaymentTransactionExecutor(ObservationRegistry observationRegistry) {
        this.observationRegistry = observationRegistry;
    }

    @Override
    @Transactional
    public <T> T execute(Supplier<T> operation) {
        return SafeObservation.observe(
                observationRegistry,
                "stageflow.db.transaction",
                "domain",
                "payment",
                operation
        );
    }
}
