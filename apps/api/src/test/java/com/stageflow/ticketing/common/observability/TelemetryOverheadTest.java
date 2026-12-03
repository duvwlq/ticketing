package com.stageflow.ticketing.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.HandlerMapping;

class TelemetryOverheadTest {

    @Test
    void keepsOneRouteSeriesAndMeetsGenerousLocalProcessingBudget() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        ApplicationTelemetry telemetry = new ApplicationTelemetry(registry, new ObjectMapper());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/events/999");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/events/{eventId}");
        ch.qos.logback.classic.Logger logger =
                (ch.qos.logback.classic.Logger) LoggerFactory.getLogger("stageflow.telemetry");
        Level previousLevel = logger.getLevel();
        logger.setLevel(Level.OFF);

        long started = System.nanoTime();
        try {
            for (int index = 0; index < 1_000; index++) {
                telemetry.completeRequest(
                        request,
                        new TelemetryContext(
                                "correlation-" + index,
                                "0123456789abcdef0123456789abcdef",
                                "0123456789abcdef"
                        ),
                        200,
                        1_000_000
                );
            }
        } finally {
            logger.setLevel(previousLevel);
        }

        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
        assertThat(registry.find("stageflow.http.requests").timers()).hasSize(1);
        assertThat(registry.get("stageflow.http.requests").timer().count()).isEqualTo(1_000);
    }
}
