package com.stageflow.ticketing.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class RateLimitLoadHarnessTest {

    @Test
    void sustainedLoadAllowsExactQuotaAcrossRotatingBurstWindows() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter();
        RateLimitRule rule = new RateLimitRule(
                RateLimitPolicy.PUBLIC_READ,
                20,
                Duration.ofSeconds(1),
                120,
                Duration.ofMinutes(1),
                1
        );
        Instant start = Instant.parse("2026-07-24T00:00:00.001Z");

        long allowed = IntStream.range(0, 1_000)
                .mapToObj(index -> limiter.consume(
                        rule,
                        "sustained-hot-key",
                        start.plusMillis(index * 50L)))
                .filter(RateLimitDecision::allowed)
                .count();

        System.out.printf(
                "RATE_LIMIT_LOAD sustained_requests=1000 allowed=%d rejected=%d tolerance=0%n",
                allowed,
                1_000 - allowed
        );
        assertThat(allowed).isEqualTo(120);
    }
}
