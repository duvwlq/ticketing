package com.stageflow.ticketing.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SafeObservationTest {

    @Test
    void executesOperationOnceWhenTelemetryStartFails() {
        ObservationRegistry registry = ObservationRegistry.create();
        registry.observationConfig().observationHandler(
                new ObservationHandler<Observation.Context>() {
                    @Override
                    public void onStart(Observation.Context context) {
                        throw new IllegalStateException("telemetry unavailable");
                    }

                    @Override
                    public boolean supportsContext(Observation.Context context) {
                        return true;
                    }
                });
        AtomicInteger executions = new AtomicInteger();

        String result = SafeObservation.observe(
                registry,
                "test.operation",
                "boundary",
                "test",
                () -> {
                    executions.incrementAndGet();
                    return "completed";
                });

        assertThat(result).isEqualTo("completed");
        assertThat(executions).hasValue(1);
    }
}
