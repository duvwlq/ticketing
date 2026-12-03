package com.stageflow.ticketing.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.sql.Connection;
import javax.sql.DataSource;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles({"db", "identity-harness"})
@TestPropertySource(properties = {
        "spring.flyway.locations=classpath:db/migration,classpath:db/testdata"
})
@Testcontainers
class JdbcRateLimiterIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL =
            new MySQLContainer<>("mysql:8.4")
                    .withUrlParam("connectionTimeZone", "UTC")
                    .withUrlParam("forceConnectionTimeZoneToSession", "true")
                    .withUrlParam("connectTimeout", "5000")
                    .withUrlParam("socketTimeout", "5000");

    @Autowired
    private JdbcRateLimiter limiter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    private final Instant now = Instant.parse("2026-07-24T00:00:00.100Z");

    @BeforeEach
    void clearBuckets() {
        jdbcTemplate.update("delete from rate_limit_buckets");
    }

    @Test
    void allowsExactlyQuotaUnderHotKeyConcurrency() throws Exception {
        RateLimitRule rule = new RateLimitRule(
                RateLimitPolicy.USER_WRITE, 10, Duration.ofMinutes(1),
                10, Duration.ofMinutes(1), 1);
        var executor = Executors.newFixedThreadPool(20);
        try {
            List<Callable<Boolean>> calls = java.util.stream.IntStream.range(0, 50)
                    .mapToObj(index -> (Callable<Boolean>) () ->
                            limiter.consume(rule, "a".repeat(64), now).allowed())
                    .toList();
            long allowed = executor.invokeAll(calls).stream()
                    .filter(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .count();
            System.out.printf(
                    "RATE_LIMIT_LOAD hot_key_requests=50 allowed=%d rejected=%d tolerance=0%n",
                    allowed,
                    50 - allowed
            );

            assertThat(allowed).isEqualTo(10);
            assertThat(jdbcTemplate.queryForObject(
                    "select max(consumed) from rate_limit_buckets", Integer.class))
                    .isEqualTo(10);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rollsBackSustainedConsumptionWhenBurstRejects() {
        RateLimitRule rule = new RateLimitRule(
                RateLimitPolicy.USER_WRITE, 1, Duration.ofMinutes(1),
                10, Duration.ofMinutes(1), 1);

        assertThat(limiter.consume(rule, "b".repeat(64), now).allowed()).isTrue();
        assertThat(limiter.consume(rule, "b".repeat(64), now).allowed()).isFalse();

        assertThat(jdbcTemplate.queryForObject(
                """
                select consumed from rate_limit_buckets
                where bucket_key = ? and window_kind = 'sustained'
                """,
                Integer.class,
                "b".repeat(64)
        )).isEqualTo(1);
    }

    @Test
    void ignoresApplicationClockSkewForQuotaWindows() {
        RateLimitRule rule = new RateLimitRule(
                RateLimitPolicy.PUBLIC_READ, 1, Duration.ofSeconds(1),
                10, Duration.ofMinutes(1), 1);

        assertThat(limiter.consume(rule, "c".repeat(64), now).allowed()).isTrue();
        assertThat(limiter.consume(rule, "c".repeat(64), now.plusSeconds(3600)).allowed())
                .isFalse();
    }

    @Test
    void removesExpiredBucketsInBoundedBatches() {
        jdbcTemplate.update(
                """
                insert into rate_limit_buckets (
                    bucket_key, policy, window_kind, window_started_at, expires_at, consumed
                ) values (?, 'PUBLIC_READ', 'burst', ?, ?, 1)
                """,
                "d".repeat(64),
                java.sql.Timestamp.from(Instant.parse("2026-07-23T00:00:00Z")),
                java.sql.Timestamp.from(Instant.parse("2026-07-23T00:00:01Z"))
        );

        assertThat(limiter.cleanupExpired(100)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rate_limit_buckets", Integer.class)).isZero();
    }

    @Test
    void convertsLockedHotKeyDelayIntoBoundedStoreFailure() throws Exception {
        RateLimitRule rule = new RateLimitRule(
                RateLimitPolicy.USER_WRITE, 10, Duration.ofMinutes(1),
                10, Duration.ofMinutes(1), 1);
        String key = "e".repeat(64);
        assertThat(limiter.consume(rule, key, now).allowed()).isTrue();

        try (Connection lockConnection = dataSource.getConnection()) {
            lockConnection.setAutoCommit(false);
            try (var statement = lockConnection.prepareStatement(
                    "select * from rate_limit_buckets where bucket_key = ? for update")) {
                statement.setString(1, key);
                statement.executeQuery();
            }

            long started = System.nanoTime();
            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> limiter.consume(rule, key, now))
                    .isInstanceOf(RateLimitStoreException.class);
            Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
            assertThat(elapsed).isLessThan(Duration.ofSeconds(2));
            lockConnection.rollback();
        }
    }
}
