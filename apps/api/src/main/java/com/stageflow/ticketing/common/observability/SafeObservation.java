package com.stageflow.ticketing.common.observability;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.function.Supplier;

public final class SafeObservation {

    private SafeObservation() {
    }

    public static <T> T observe(
            ObservationRegistry registry,
            String name,
            String tagKey,
            String tagValue,
            Supplier<T> operation
    ) {
        Observation observation;
        try {
            observation = Observation.start(name, registry);
            observation.lowCardinalityKeyValue(tagKey, tagValue);
        } catch (RuntimeException telemetryFailure) {
            return operation.get();
        }

        Observation.Scope scope;
        try {
            scope = observation.openScope();
        } catch (RuntimeException telemetryFailure) {
            safely(observation::stop);
            return operation.get();
        }

        try {
            return operation.get();
        } finally {
            safely(scope::close);
            safely(observation::stop);
        }
    }

    public static void observe(
            ObservationRegistry registry,
            String name,
            String tagKey,
            String tagValue,
            Runnable operation
    ) {
        observe(registry, name, tagKey, tagValue, () -> {
            operation.run();
            return null;
        });
    }

    private static void safely(Runnable telemetryOperation) {
        try {
            telemetryOperation.run();
        } catch (RuntimeException ignored) {
            // Telemetry must not replace the application result.
        }
    }
}
