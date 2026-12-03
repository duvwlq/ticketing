package com.stageflow.ticketing.common.ratelimit;

import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.security.SecurityErrorResponseWriter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;

@Component
public class RateLimitResponseWriter {

    private final SecurityErrorResponseWriter errorWriter;

    public RateLimitResponseWriter(SecurityErrorResponseWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    public void rateLimited(HttpServletResponse response, long retryAfterSeconds)
            throws IOException {
        response.setHeader("Retry-After", Long.toString(Math.max(1, retryAfterSeconds)));
        errorWriter.write(response, ErrorCode.RATE_LIMITED);
    }

    public void unavailable(HttpServletResponse response) throws IOException {
        errorWriter.write(response, ErrorCode.RATE_LIMIT_UNAVAILABLE);
    }
}
