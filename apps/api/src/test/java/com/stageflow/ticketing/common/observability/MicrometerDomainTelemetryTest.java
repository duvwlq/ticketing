package com.stageflow.ticketing.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class MicrometerDomainTelemetryTest {

    @Test
    void recordsCountsAndNonNegativeLagWithoutIdentifierTags() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerDomainTelemetry telemetry = new MicrometerDomainTelemetry(registry);

        telemetry.admissionSucceeded(2, List.of(Duration.ofSeconds(2), Duration.ofSeconds(-1)));
        telemetry.expirationSucceeded(1, List.of(Duration.ofSeconds(3)));
        telemetry.admissionFailed();
        telemetry.expirationFailed();

        assertThat(registry.get("stageflow.queue.admission.allowed").counter().count()).isEqualTo(2);
        assertThat(registry.get("stageflow.reservation.expiration.expired").counter().count())
                .isEqualTo(1);
        assertThat(registry.get("stageflow.queue.admission.lag").timer().count()).isEqualTo(2);
        assertThat(registry.get("stageflow.queue.admission.lag").timer().totalTime(
                java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(2);
        assertThat(registry.getMeters()).allSatisfy(meter ->
                assertThat(meter.getId().getTags()).allSatisfy(tag ->
                        assertThat(tag.getKey()).isIn("outcome")));
    }
}
