package com.stageflow.ticketing.common.ratelimit;

import java.time.Instant;

public interface RateLimiter {

    RateLimitDecision consume(RateLimitRule rule, String bucketKey, Instant now);
}
