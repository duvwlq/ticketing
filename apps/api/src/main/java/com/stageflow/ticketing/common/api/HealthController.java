package com.stageflow.ticketing.common.api;

import java.time.Clock;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final Clock clock;

    public HealthController(Clock clock) {
        this.clock = clock;
    }

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("ticketing-api", "UP", "liveness", Instant.now(clock));
    }

    public record HealthResponse(
            String service,
            String status,
            String scope,
            Instant timestamp
    ) {
    }
}
