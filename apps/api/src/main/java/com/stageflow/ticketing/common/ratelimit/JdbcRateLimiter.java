package com.stageflow.ticketing.common.ratelimit;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile("db")
public class JdbcRateLimiter implements RateLimiter {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;
    private final AtomicLong consumptionCount = new AtomicLong();

    public JdbcRateLimiter(
            DataSource dataSource,
            TransactionTemplate transactionTemplate,
            RateLimitProperties properties
    ) {
        this.jdbc = new JdbcTemplate(dataSource);
        long timeoutMillis = Math.max(1, properties.getStoreTimeout().toMillis());
        this.jdbc.setQueryTimeout((int) Math.max(1, Math.ceil(timeoutMillis / 1000.0)));
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public RateLimitDecision consume(RateLimitRule rule, String bucketKey, Instant now) {
        if (consumptionCount.incrementAndGet() % 100 == 0) {
            safelyCleanup(100);
        }
        try {
            return transactionTemplate.execute(status -> consumeAtomically(rule, bucketKey));
        } catch (QuotaRejected rejected) {
            return RateLimitDecision.rejected(rejected.retryAfter);
        } catch (RuntimeException exception) {
            throw new RateLimitStoreException("Rate limit store unavailable", exception);
        }
    }

    public int cleanupExpired(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("Cleanup limit must be positive");
        }
        Integer removed = transactionTemplate.execute(status -> jdbc.update("""
                delete from rate_limit_buckets
                where expires_at <= current_timestamp(6)
                order by expires_at
                limit ?
                """, limit));
        return removed == null ? 0 : removed;
    }

    private void safelyCleanup(int limit) {
        try {
            cleanupExpired(limit);
        } catch (RuntimeException ignored) {
            // Expiry maintenance must not replace the quota decision.
        }
    }

    private RateLimitDecision consumeAtomically(RateLimitRule rule, String bucketKey) {
        Timestamp databaseTimestamp = jdbc.queryForObject(
                "select current_timestamp(6)", Timestamp.class);
        Instant quotaNow = databaseTimestamp.toInstant();

        // A stable lock order prevents sustained/burst transactions from deadlocking.
        consumeWindow(rule, bucketKey, "burst", quotaNow,
                rule.burstWindow(), rule.burstLimit());
        consumeWindow(rule, bucketKey, "sustained", quotaNow,
                rule.sustainedWindow(), rule.sustainedLimit());
        return RateLimitDecision.allowedDecision();
    }

    private void consumeWindow(
            RateLimitRule rule,
            String bucketKey,
            String kind,
            Instant now,
            Duration duration,
            int limit
    ) {
        Instant start = windowStart(now, duration);
        Instant end = start.plus(duration);
        Instant expiresAt = end.plus(duration);

        jdbc.update("""
                insert into rate_limit_buckets (
                    bucket_key, policy, window_kind, window_started_at, expires_at, consumed
                ) values (?, ?, ?, ?, ?, 0)
                on duplicate key update bucket_key = rate_limit_buckets.bucket_key
                """, bucketKey, rule.policy().name(), kind,
                Timestamp.from(start), Timestamp.from(expiresAt));

        BucketState current = jdbc.queryForObject("""
                select window_started_at, consumed
                from rate_limit_buckets
                where bucket_key = ? and window_kind = ?
                for update
                """, (resultSet, row) -> new BucketState(
                resultSet.getTimestamp("window_started_at").toInstant(),
                resultSet.getInt("consumed")
        ), bucketKey, kind);

        int consumed = current.windowStartedAt.equals(start) ? current.consumed : 0;
        if (current.windowStartedAt.isAfter(start) || consumed + rule.cost() > limit) {
            throw new QuotaRejected(Duration.between(now, end).isNegative()
                    ? Duration.ZERO
                    : Duration.between(now, end));
        }

        jdbc.update("""
                update rate_limit_buckets
                set policy = ?, window_started_at = ?, expires_at = ?, consumed = ?
                where bucket_key = ? and window_kind = ?
                """, rule.policy().name(), Timestamp.from(start), Timestamp.from(expiresAt),
                consumed + rule.cost(), bucketKey, kind);
    }

    private Instant windowStart(Instant now, Duration duration) {
        long windowMillis = duration.toMillis();
        long startMillis = Math.floorDiv(now.toEpochMilli(), windowMillis) * windowMillis;
        return Instant.ofEpochMilli(startMillis);
    }

    private record BucketState(Instant windowStartedAt, int consumed) {
    }

    private static final class QuotaRejected extends RuntimeException {
        private final Duration retryAfter;

        private QuotaRejected(Duration retryAfter) {
            this.retryAfter = retryAfter;
        }
    }
}
