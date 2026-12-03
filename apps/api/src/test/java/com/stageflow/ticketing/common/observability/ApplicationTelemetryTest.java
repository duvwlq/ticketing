package com.stageflow.ticketing.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stageflow.ticketing.common.error.ErrorCode;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Collection;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.HandlerMapping;

class ApplicationTelemetryTest {

    private static final TelemetryContext CONTEXT = new TelemetryContext(
            "correlation-id",
            "0123456789abcdef0123456789abcdef",
            "0123456789abcdef"
    );

    @Test
    void mapsReachableReservationConflictsToBoundedCreateAndCancelOperations() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        ApplicationTelemetry telemetry = new ApplicationTelemetry(registry, new ObjectMapper());

        completeConflict(
                telemetry,
                "/api/reservations",
                "/api/reservations",
                ErrorCode.SEAT_NOT_RESERVABLE
        );
        completeConflict(
                telemetry,
                "/api/reservations/941/cancel",
                "/api/reservations/{reservationId}/cancel",
                ErrorCode.RESERVATION_NOT_CANCELABLE
        );

        assertThat(registry.get("stageflow.reservation.conflicts")
                .tags("operation", "create", "reason", "SEAT_NOT_RESERVABLE")
                .counter()
                .count()).isEqualTo(1);
        assertThat(registry.get("stageflow.reservation.conflicts")
                .tags("operation", "cancel", "reason", "RESERVATION_NOT_CANCELABLE")
                .counter()
                .count()).isEqualTo(1);

        Collection<Meter> requestMeters = registry.find("stageflow.http.requests").meters();
        assertThat(requestMeters).extracting(meter -> meter.getId().getTag("route"))
                .contains("/api/reservations", "/api/reservations/{reservationId}/cancel")
                .allSatisfy(route -> assertThat(route).doesNotContain("941"));
    }

    private void completeConflict(
            ApplicationTelemetry telemetry,
            String requestUri,
            String route,
            ErrorCode errorCode
    ) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", requestUri);
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, route);
        TelemetryErrorContext.set(request, errorCode);

        telemetry.completeRequest(request, CONTEXT, errorCode.status().value(), 1_000_000);
    }
}
