package com.stageflow.ticketing.common.ratelimit;

public record RateLimitTarget(
        RateLimitPolicy policy,
        String identityMaterial,
        int cost
) {
}
