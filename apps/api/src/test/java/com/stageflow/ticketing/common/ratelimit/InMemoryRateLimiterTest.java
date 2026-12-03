package com.stageflow.ticketing.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class InMemoryRateLimiterTest {

    private final InMemoryRateLimiter limiter = new InMemoryRateLimiter();
    private final Instant now = Instant.parse("2026-07-24T00:00:00.100Z");

    @Test
    void rejectsBurstWithoutPartiallyConsumingSustainedWindow() {
        RateLimitRule rule = new RateLimitRule(
                RateLimitPolicy.USER_WRITE, 1, Duration.ofSeconds(1),
                10, Duration.ofMinutes(1), 1);

        assertThat(limiter.consume(rule, "key", now).allowed()).isTrue();
        RateLimitDecision rejected = limiter.consume(rule, "key", now.plusMillis(1));
        assertThat(rejected.allowed()).isFalse();
        assertThat(rejected.retryAfterSeconds()).isEqualTo(1);

        assertThat(limiter.consume(rule, "key", now.plusSeconds(1)).allowed()).isTrue();
    }

    @Test
    void sustainedWindowSurvivesBurstWindowRotation() {
        RateLimitRule rule = new RateLimitRule(
                RateLimitPolicy.PUBLIC_READ, 2, Duration.ofSeconds(1),
                2, Duration.ofMinutes(1), 1);

        assertThat(limiter.consume(rule, "key", now).allowed()).isTrue();
        assertThat(limiter.consume(rule, "key", now.plusSeconds(1)).allowed()).isTrue();

        RateLimitDecision rejected = limiter.consume(rule, "key", now.plusSeconds(2));
        assertThat(rejected.allowed()).isFalse();
        assertThat(rejected.retryAfterSeconds()).isEqualTo(58);
    }

    @Test
    void isolatesDifferentIdentityKeys() {
        RateLimitRule rule = new RateLimitRule(
                RateLimitPolicy.OPERATOR, 1, Duration.ofSeconds(1),
                1, Duration.ofMinutes(1), 1);

        assertThat(limiter.consume(rule, "operator-a", now).allowed()).isTrue();
        assertThat(limiter.consume(rule, "operator-b", now).allowed()).isTrue();
    }
}
