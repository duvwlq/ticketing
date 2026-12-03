package com.stageflow.ticketing.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TelemetryContextFactoryTest {

    private final TelemetryContextFactory factory = new TelemetryContextFactory();

    @Test
    void preservesValidatedCorrelationAndTraceIdButCreatesServerSpan() {
        TelemetryContext context = factory.create(
                "client-correlation-123",
                "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01"
        );

        assertThat(context.correlationId()).isEqualTo("client-correlation-123");
        assertThat(context.traceId()).isEqualTo("0123456789abcdef0123456789abcdef");
        assertThat(context.spanId()).matches("[0-9a-f]{16}");
        assertThat(context.spanId()).isNotEqualTo("0123456789abcdef");
    }

    @Test
    void replacesMalformedAndZeroContextWithoutReflectingInput() {
        TelemetryContext context = factory.create(
                "bad\ncorrelation",
                "00-00000000000000000000000000000000-0000000000000000-01"
        );

        assertThat(context.correlationId()).matches("[0-9a-f-]{36}");
        assertThat(context.correlationId()).doesNotContain("bad");
        assertThat(context.traceId()).matches("[0-9a-f]{32}")
                .isNotEqualTo("00000000000000000000000000000000");
    }
}
