package com.stageflow.ticketing.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class RateLimitTelemetryTest {

    @Test
    void recordsOnlyBoundedPolicyOutcomeAndFailureModeTags() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimitTelemetry telemetry = new RateLimitTelemetry(registry);

        telemetry.record(RateLimitPolicy.USER_WRITE, "allowed");
        telemetry.record(RateLimitPolicy.USER_WRITE, "rejected");

        assertThat(registry.find("stageflow.rate_limit.requests").counters())
                .hasSize(2)
                .allSatisfy(counter -> assertThat(counter.getId().getTags())
                        .extracting(tag -> tag.getKey())
                        .containsExactlyInAnyOrder("failure_mode", "outcome", "policy"));
    }
}
