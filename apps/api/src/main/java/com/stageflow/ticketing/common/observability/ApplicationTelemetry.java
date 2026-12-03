package com.stageflow.ticketing.common.observability;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerMapping;

@Component
public class ApplicationTelemetry {

    private static final Logger LOGGER =
            LoggerFactory.getLogger("stageflow.telemetry");

    private final MeterRegistry meterRegistry;
    private final ObjectMapper objectMapper;

    public ApplicationTelemetry(MeterRegistry meterRegistry, ObjectMapper objectMapper) {
        this.meterRegistry = meterRegistry;
        this.objectMapper = objectMapper;
    }

    public void completeRequest(
            HttpServletRequest request,
            TelemetryContext context,
            int status,
            long durationNanos
    ) {
        String method = boundedMethod(request.getMethod());
        String route = boundedRoute(request);
        String domain = domain(request.getRequestURI());
        String outcome = outcome(status);
        String errorCode = TelemetryErrorContext.get(request);

        Timer.builder("stageflow.http.requests")
                .description("StageFlow bounded HTTP request latency")
                .tags(
                        "method", method,
                        "route", route,
                        "domain", domain,
                        "outcome", outcome,
                        "status", Integer.toString(status),
                        "error_code", errorCode
                )
                .publishPercentiles(0.95, 0.99)
                .publishPercentileHistogram()
                .register(meterRegistry)
                .record(Duration.ofNanos(Math.max(0, durationNanos)));

        if ("reservation".equals(domain) && !"NONE".equals(errorCode)
                && isReservationConflict(errorCode)) {
            Counter.builder("stageflow.reservation.conflicts")
                    .tags("operation", reservationOperation(route), "reason", errorCode)
                    .register(meterRegistry)
                    .increment();
        }

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("event", "http.request.completed");
        event.put("correlationId", context.correlationId());
        event.put("traceId", context.traceId());
        event.put("method", method);
        event.put("route", route);
        event.put("domain", domain);
        event.put("status", status);
        event.put("outcome", outcome);
        event.put("errorCode", errorCode);
        event.put("durationMs", Math.round(durationNanos / 1_000_000.0 * 100.0) / 100.0);
        try {
            LOGGER.info(objectMapper.writeValueAsString(event));
        } catch (JsonProcessingException exception) {
            LOGGER.warn("{\"event\":\"telemetry.serialization.failed\"}");
        }
    }

    public void securityEvent(String reason) {
        Counter.builder("stageflow.security.events")
                .tags("outcome", "rejected", "reason", reason)
                .register(meterRegistry)
                .increment();
    }

    private String boundedMethod(String method) {
        return switch (method) {
            case "GET", "POST", "PATCH", "PUT", "DELETE" -> method;
            default -> "OTHER";
        };
    }

    private String boundedRoute(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (pattern instanceof String route && route.startsWith("/")) {
            return route;
        }
        String path = request.getRequestURI();
        if (path.startsWith("/api/queue/")) {
            return "/api/queue/**";
        }
        if (path.startsWith("/api/reservations/")) {
            return "/api/reservations/**";
        }
        if (path.startsWith("/api/payments/")) {
            return "/api/payments/**";
        }
        if (path.startsWith("/api/payment-webhooks/")) {
            return "/api/payment-webhooks/**";
        }
        if (path.startsWith("/api/admin/payments/")) {
            return "/api/admin/payments/**";
        }
        if (path.startsWith("/api/members/")) {
            return "/api/members/**";
        }
        if (path.startsWith("/api/admin/members")) {
            return "/api/admin/members/**";
        }
        if (path.startsWith("/actuator/")) {
            return "/actuator/**";
        }
        return "UNMATCHED";
    }

    private String domain(String path) {
        if (path.startsWith("/api/queue/")) {
            return "queue";
        }
        if (path.equals("/api/reservations") || path.startsWith("/api/reservations/")) {
            return "reservation";
        }
        if (path.startsWith("/api/payments")
                || path.startsWith("/api/payment-webhooks")
                || path.startsWith("/api/admin/payments")) {
            return "payment";
        }
        if (path.startsWith("/api/members/") || path.startsWith("/api/admin/members")) {
            return "member";
        }
        if (path.startsWith("/actuator/")) {
            return "operations";
        }
        if (path.startsWith("/api/events") || path.startsWith("/api/schedules")
                || path.equals("/api/health")) {
            return "public";
        }
        return "other";
    }

    private String outcome(int status) {
        if (status >= 500) {
            return "server_error";
        }
        if (status >= 400) {
            return "client_error";
        }
        return "success";
    }

    private boolean isReservationConflict(String errorCode) {
        return errorCode.equals("SEAT_NOT_RESERVABLE")
                || errorCode.equals("USER_PENDING_RESERVATION_LIMIT_EXCEEDED")
                || errorCode.equals("RESERVATION_NOT_CONFIRMABLE")
                || errorCode.equals("RESERVATION_NOT_CANCELABLE");
    }

    private String reservationOperation(String route) {
        if (route.endsWith("/cancel")) {
            return "cancel";
        }
        return "create";
    }
}
