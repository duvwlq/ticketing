package com.stageflow.ticketing.common.observability;

import java.time.Duration;
import java.util.List;

public interface DomainTelemetry {

    void admissionSucceeded(int allowedCount, List<Duration> lags);

    void admissionFailed();

    void expirationSucceeded(int expiredCount, List<Duration> lags);

    void expirationFailed();

    static DomainTelemetry noop() {
        return new DomainTelemetry() {
            @Override
            public void admissionSucceeded(int allowedCount, List<Duration> lags) {
            }

            @Override
            public void admissionFailed() {
            }

            @Override
            public void expirationSucceeded(int expiredCount, List<Duration> lags) {
            }

            @Override
            public void expirationFailed() {
            }
        };
    }
}
