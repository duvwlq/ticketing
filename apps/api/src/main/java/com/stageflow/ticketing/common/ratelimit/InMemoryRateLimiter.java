package com.stageflow.ticketing.common.ratelimit;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!db")
public class InMemoryRateLimiter implements RateLimiter {

    private final Map<BucketId, Bucket> buckets = new HashMap<>();

    @Override
    public synchronized RateLimitDecision consume(
            RateLimitRule rule,
            String bucketKey,
            Instant now
    ) {
        Window burst = window(now, rule.burstWindow());
        Window sustained = window(now, rule.sustainedWindow());
        BucketId burstId = new BucketId(bucketKey, "burst");
        BucketId sustainedId = new BucketId(bucketKey, "sustained");
        int burstUsed = currentUsage(burstId, burst.start());
        int sustainedUsed = currentUsage(sustainedId, sustained.start());

        Duration retry = Duration.ZERO;
        if (burstUsed + rule.cost() > rule.burstLimit()) {
            retry = Duration.between(now, burst.end());
        }
        if (sustainedUsed + rule.cost() > rule.sustainedLimit()) {
            Duration sustainedRetry = Duration.between(now, sustained.end());
            if (sustainedRetry.compareTo(retry) > 0) {
                retry = sustainedRetry;
            }
        }
        if (!retry.isZero()) {
            return RateLimitDecision.rejected(retry);
        }

        buckets.put(burstId, new Bucket(burst.start(), burstUsed + rule.cost()));
        buckets.put(sustainedId, new Bucket(sustained.start(), sustainedUsed + rule.cost()));
        return RateLimitDecision.allowedDecision();
    }

    private int currentUsage(BucketId id, Instant start) {
        Bucket bucket = buckets.get(id);
        return bucket != null && bucket.windowStart().equals(start) ? bucket.consumed() : 0;
    }

    private Window window(Instant now, Duration duration) {
        long windowMillis = duration.toMillis();
        long startMillis = Math.floorDiv(now.toEpochMilli(), windowMillis) * windowMillis;
        Instant start = Instant.ofEpochMilli(startMillis);
        return new Window(start, start.plus(duration));
    }

    private record BucketId(String key, String kind) {
    }

    private record Bucket(Instant windowStart, int consumed) {
    }

    private record Window(Instant start, Instant end) {
    }
}
