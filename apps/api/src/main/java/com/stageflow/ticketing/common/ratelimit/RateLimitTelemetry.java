package com.stageflow.ticketing.common.ratelimit;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class RateLimitTelemetry {

    private final MeterRegistry registry;

    public RateLimitTelemetry(MeterRegistry registry) {
        this.registry = registry;
    }

    public void record(RateLimitPolicy policy, String outcome) {
        try {
            Counter.builder("stageflow.rate_limit.requests")
                    .tags(
                            "policy", policy.name(),
                            "outcome", outcome,
                            "failure_mode", policy.failureMode().name())
                    .register(registry)
                    .increment();
        } catch (RuntimeException ignored) {
            // Telemetry must not alter traffic protection behavior.
        }
    }
}
