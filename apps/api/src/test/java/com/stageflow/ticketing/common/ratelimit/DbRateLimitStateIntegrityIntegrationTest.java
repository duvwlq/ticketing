package com.stageflow.ticketing.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"db", "identity-harness"})
@TestPropertySource(properties = {
        "spring.flyway.locations=classpath:db/migration,classpath:db/testdata",
        "ticketing.rate-limit.enabled=true"
})
@Import(DbRateLimitStateIntegrityIntegrationTest.FixedClockConfig.class)
@Testcontainers
@WithUserDetails("user11")
class DbRateLimitStateIntegrityIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-07-24T00:00:00.100Z");
    private static final String QUEUE_TOKEN = "phase12-allowed-token";

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL =
            new MySQLContainer<>("mysql:8.4")
                    .withUrlParam("connectionTimeZone", "UTC")
                    .withUrlParam("forceConnectionTimeZoneToSession", "true")
                    .withUrlParam("connectTimeout", "5000")
                    .withUrlParam("socketTimeout", "5000");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RateLimiter limiter;

    @Autowired
    private RateLimitProperties properties;

    @Autowired
    private RateLimitKeyDigester digester;

    @BeforeEach
    void resetState() {
        jdbcTemplate.update("delete from rate_limit_buckets");
        jdbcTemplate.update("delete from reservations");
        jdbcTemplate.update("delete from queue_entries");
        jdbcTemplate.update("update seats set status = 'AVAILABLE'");
        jdbcTemplate.update(
                """
                insert into queue_entries (
                    token, event_id, user_id, position, status, entered_at, expires_at
                ) values (?, 1, 11, 1, 'ALLOWED', ?, ?)
                """,
                QUEUE_TOKEN,
                NOW.minusSeconds(10).atOffset(ZoneOffset.UTC),
                NOW.plusSeconds(600).atOffset(ZoneOffset.UTC)
        );
    }

    @Test
    void rejectedReservationDoesNotMutateQueueReservationOrSeat() throws Exception {
        String bucketKey = digester.digest(
                "USER_WRITE|user11|reservations|" + QUEUE_TOKEN);
        RateLimitRule rule = properties.rule(RateLimitPolicy.USER_WRITE, 2);
        assertThat(limiter.consume(rule, bucketKey, NOW).allowed()).isTrue();

        mockMvc.perform(post("/api/reservations")
                        .header("X-Queue-Token", QUEUE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 301}
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from reservations", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select status from seats where id = 301", String.class))
                .isEqualTo("AVAILABLE");
        assertThat(jdbcTemplate.queryForObject(
                "select status from queue_entries where token = ?",
                String.class,
                QUEUE_TOKEN
        )).isEqualTo("ALLOWED");
    }

    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        Clock phase12DbClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
