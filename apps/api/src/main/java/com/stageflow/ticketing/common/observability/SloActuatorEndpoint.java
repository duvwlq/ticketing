package com.stageflow.ticketing.common.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.stereotype.Component;

@Component
@Endpoint(id = "slo")
public class SloActuatorEndpoint {

    private final MeterRegistry registry;
    private final SloPolicyProperties policy;

    public SloActuatorEndpoint(MeterRegistry registry, SloPolicyProperties policy) {
        this.registry = registry;
        this.policy = policy;
    }

    @ReadOperation
    public Map<String, Object> snapshot() {
        Collection<Timer> httpTimers = registry.find("stageflow.http.requests").timers();
        long total = httpTimers.stream().mapToLong(Timer::count).sum();
        long serverErrors = httpTimers.stream()
                .filter(timer -> "server_error".equals(timer.getId().getTag("outcome")))
                .mapToLong(Timer::count)
                .sum();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("evidence", "LOCAL_PROCESS_ONLY");
        result.put("requestCount", total);
        result.put("serverErrorCount", serverErrors);
        result.put("availability", total == 0 ? 1.0 : (double) (total - serverErrors) / total);
        result.put("latencyP95Ms", percentileMillis(httpTimers, 0.95));
        result.put("latencyP99Ms", percentileMillis(httpTimers, 0.99));
        result.put("admissionLagP95Ms", percentileMillis(
                registry.find("stageflow.queue.admission.lag").timers(), 0.95));
        result.put("expirationLagP95Ms", percentileMillis(
                registry.find("stageflow.reservation.expiration.lag").timers(), 0.95));
        result.put("policy", policy());
        return result;
    }

    private Map<String, Object> policy() {
        return Map.of(
                "availability", policy.getAvailability(),
                "latencyP95Ms", policy.getLatencyP95().toMillis(),
                "latencyP99Ms", policy.getLatencyP99().toMillis(),
                "admissionLagP95Ms", policy.getAdmissionLagP95().toMillis(),
                "expirationLagP95Ms", policy.getExpirationLagP95().toMillis(),
                "readiness", policy.getReadiness(),
                "firingWindows", policy.getFiringWindows()
        );
    }

    private double percentileMillis(Collection<Timer> timers, double percentile) {
        return timers.stream()
                .mapToDouble(timer -> timer.takeSnapshot().percentileValues().length == 0
                        ? 0
                        : percentile(timer, percentile).toMillis())
                .max()
                .orElse(0);
    }

    private Duration percentile(Timer timer, double target) {
        return java.util.Arrays.stream(timer.takeSnapshot().percentileValues())
                .filter(value -> Math.abs(value.percentile() - target) < 0.001)
                .findFirst()
                .map(value -> Duration.ofNanos((long) value.value(
                        java.util.concurrent.TimeUnit.NANOSECONDS)))
                .orElse(Duration.ZERO);
    }
}
