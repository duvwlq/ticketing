package com.stageflow.ticketing.common.observability;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestTelemetryFilter extends OncePerRequestFilter {

    public static final String CORRELATION_HEADER = "X-Correlation-ID";

    private final TelemetryContextFactory contextFactory;
    private final ApplicationTelemetry telemetry;
    private final ObservationRegistry observationRegistry;

    public RequestTelemetryFilter(
            TelemetryContextFactory contextFactory,
            ApplicationTelemetry telemetry,
            ObservationRegistry observationRegistry
    ) {
        this.contextFactory = contextFactory;
        this.telemetry = telemetry;
        this.observationRegistry = observationRegistry;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        TelemetryContext context = contextFactory.create(
                request.getHeader(CORRELATION_HEADER),
                request.getHeader("traceparent")
        );
        response.setHeader(CORRELATION_HEADER, context.correlationId());
        response.setHeader("traceparent", context.traceparent());
        MDC.put("correlationId", context.correlationId());
        MDC.put("traceId", context.traceId());
        MDC.put("spanId", context.spanId());

        Observation observation = startObservation(request);
        Observation.Scope scope = openScope(observation);
        long startedAt = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            int status = response.getStatus() == 0 ? 500 : response.getStatus();
            safely(() -> {
                if (observation != null) {
                    observation.lowCardinalityKeyValue(
                            "outcome", status >= 500 ? "error" : "complete");
                }
            });
            safely(() -> {
                if (scope != null) {
                    scope.close();
                }
            });
            safely(() -> {
                if (observation != null) {
                    observation.stop();
                }
            });
            safely(() -> telemetry.completeRequest(
                    request, context, status, System.nanoTime() - startedAt));
            MDC.remove("correlationId");
            MDC.remove("traceId");
            MDC.remove("spanId");
        }
    }

    private Observation startObservation(HttpServletRequest request) {
        try {
            Observation observation = Observation.start(
                    "stageflow.http.server", observationRegistry);
            observation.lowCardinalityKeyValue("method", boundedMethod(request.getMethod()));
            return observation;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private Observation.Scope openScope(Observation observation) {
        if (observation == null) {
            return null;
        }
        try {
            return observation.openScope();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private void safely(Runnable telemetryOperation) {
        try {
            telemetryOperation.run();
        } catch (RuntimeException ignored) {
            // Telemetry must not replace the HTTP result.
        }
    }

    private String boundedMethod(String method) {
        return switch (method) {
            case "GET", "POST", "PATCH", "PUT", "DELETE" -> method;
            default -> "OTHER";
        };
    }
}
