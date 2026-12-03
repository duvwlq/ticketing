package com.stageflow.ticketing.feature.member;

import java.util.function.Supplier;
import io.micrometer.observation.ObservationRegistry;
import com.stageflow.ticketing.common.observability.SafeObservation;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("db")
public class JdbcMemberTransactionExecutor implements MemberTransactionExecutor {

    private final ObservationRegistry observationRegistry;

    public JdbcMemberTransactionExecutor(ObservationRegistry observationRegistry) {
        this.observationRegistry = observationRegistry;
    }

    @Override
    @Transactional
    public <T> T execute(Supplier<T> operation) {
        return SafeObservation.observe(
                observationRegistry, "stageflow.db.transaction",
                "domain", "member", operation
        );
    }
}
