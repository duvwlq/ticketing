package com.stageflow.ticketing.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stageflow.ticketing.common.api.ErrorResponse;
import com.stageflow.ticketing.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

@Component
public class SecurityErrorResponseWriter {

    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SecurityErrorResponseWriter(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), new ErrorResponse(
                errorCode.name(),
                errorCode.message(),
                Instant.now(clock)
        ));
    }
}
