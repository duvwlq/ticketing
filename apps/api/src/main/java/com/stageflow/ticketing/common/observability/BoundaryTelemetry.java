package com.stageflow.ticketing.common.observability;

import io.micrometer.observation.ObservationRegistry;
import org.springframework.stereotype.Component;

@Component
public class BoundaryTelemetry {

    private final ObservationRegistry registry;

    public BoundaryTelemetry(ObservationRegistry registry) {
        this.registry = registry;
    }

    public void verificationDelivery(Runnable delivery) {
        SafeObservation.observe(
                registry,
                "stageflow.external.verification-delivery",
                "provider",
                "verification",
                delivery
        );
    }
}
