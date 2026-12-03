package com.stageflow.ticketing.common.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class MicrometerDomainTelemetry implements DomainTelemetry {

    private final MeterRegistry registry;

    public MicrometerDomainTelemetry(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void admissionSucceeded(int allowedCount, List<Duration> lags) {
        safely(() -> {
            counter("stageflow.queue.admission.processed", "success").increment();
            Counter.builder("stageflow.queue.admission.allowed")
                    .register(registry)
                    .increment(allowedCount);
            recordLags("stageflow.queue.admission.lag", "success", lags);
        });
    }

    @Override
    public void admissionFailed() {
        safely(() -> counter("stageflow.queue.admission.processed", "failure").increment());
    }

    @Override
    public void expirationSucceeded(int expiredCount, List<Duration> lags) {
        safely(() -> {
            counter("stageflow.reservation.expiration.processed", "success").increment();
            Counter.builder("stageflow.reservation.expiration.expired")
                    .register(registry)
                    .increment(expiredCount);
            recordLags("stageflow.reservation.expiration.lag", "success", lags);
        });
    }

    @Override
    public void expirationFailed() {
        safely(() -> counter(
                "stageflow.reservation.expiration.processed", "failure").increment());
    }

    private Counter counter(String name, String outcome) {
        return Counter.builder(name)
                .tag("outcome", outcome)
                .register(registry);
    }

    private void recordLags(String name, String outcome, List<Duration> lags) {
        Timer timer = Timer.builder(name)
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .register(registry);
        lags.forEach(lag -> timer.record(lag.isNegative() ? Duration.ZERO : lag));
    }

    private void safely(Runnable operation) {
        try {
            operation.run();
        } catch (RuntimeException ignored) {
            // Metrics must not change a domain operation result.
        }
    }
}
