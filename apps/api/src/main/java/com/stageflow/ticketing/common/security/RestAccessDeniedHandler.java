package com.stageflow.ticketing.common.security;

import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.observability.ApplicationTelemetry;
import com.stageflow.ticketing.common.observability.TelemetryErrorContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final SecurityErrorResponseWriter responseWriter;
    private final ApplicationTelemetry telemetry;

    public RestAccessDeniedHandler(
            SecurityErrorResponseWriter responseWriter,
            ApplicationTelemetry telemetry
    ) {
        this.responseWriter = responseWriter;
        this.telemetry = telemetry;
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        TelemetryErrorContext.set(request, ErrorCode.ACCESS_DENIED);
        try {
            telemetry.securityEvent("ACCESS_DENIED");
        } catch (RuntimeException ignored) {
            // Authorization responses must not depend on telemetry availability.
        }
        responseWriter.write(response, ErrorCode.ACCESS_DENIED);
    }
}
