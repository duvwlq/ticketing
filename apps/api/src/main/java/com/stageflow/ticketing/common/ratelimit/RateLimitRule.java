package com.stageflow.ticketing.common.ratelimit;

import java.time.Duration;

public record RateLimitRule(
        RateLimitPolicy policy,
        int burstLimit,
        Duration burstWindow,
        int sustainedLimit,
        Duration sustainedWindow,
        int cost
) {
    public RateLimitRule {
        if (burstLimit < 1 || sustainedLimit < 1 || cost < 1
                || burstWindow.isZero() || burstWindow.isNegative()
                || sustainedWindow.isZero() || sustainedWindow.isNegative()) {
            throw new IllegalArgumentException("Rate limit values must be positive");
        }
    }

    public static RateLimitRule forPolicy(RateLimitPolicy policy) {
        return forPolicy(policy, 1);
    }

    public static RateLimitRule forPolicy(RateLimitPolicy policy, int cost) {
        return new RateLimitRule(
                policy, policy.burstLimit(), Duration.ofSeconds(1),
                policy.sustainedLimit(), Duration.ofMinutes(1), cost);
    }
}
