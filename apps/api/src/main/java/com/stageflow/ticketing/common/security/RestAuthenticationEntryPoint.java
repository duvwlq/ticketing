package com.stageflow.ticketing.common.security;

import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.observability.ApplicationTelemetry;
import com.stageflow.ticketing.common.observability.TelemetryErrorContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final SecurityErrorResponseWriter responseWriter;
    private final ApplicationTelemetry telemetry;

    public RestAuthenticationEntryPoint(
            SecurityErrorResponseWriter responseWriter,
            ApplicationTelemetry telemetry
    ) {
        this.responseWriter = responseWriter;
        this.telemetry = telemetry;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authenticationException
    ) throws IOException {
        TelemetryErrorContext.set(request, ErrorCode.UNAUTHENTICATED);
        try {
            telemetry.securityEvent("UNAUTHENTICATED");
        } catch (RuntimeException ignored) {
            // Authentication responses must not depend on telemetry availability.
        }
        responseWriter.write(response, ErrorCode.UNAUTHENTICATED);
    }
}
