package com.stageflow.ticketing.common.observability;

public record TelemetryContext(
        String correlationId,
        String traceId,
        String spanId
) {
    public String traceparent() {
        return "00-" + traceId + "-" + spanId + "-01";
    }
}
