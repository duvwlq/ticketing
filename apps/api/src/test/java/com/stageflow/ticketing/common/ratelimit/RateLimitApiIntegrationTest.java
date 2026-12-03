package com.stageflow.ticketing.common.ratelimit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "ticketing.rate-limit.enabled=true")
@Import(RateLimitApiIntegrationTest.FixedClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class RateLimitApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsStable429BodyAndRetryAfterAfterBurstQuota() throws Exception {
        for (int request = 0; request < 20; request++) {
            mockMvc.perform(get("/api/events/1").with(mock -> {
                        mock.setRemoteAddr("203.0.113.10");
                        return mock;
                    }))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/events/1").with(mock -> {
                    mock.setRemoteAddr("203.0.113.10");
                    return mock;
                }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.message").value("Request quota exceeded"));
    }

    @Test
    void spoofedForwardedAddressesCannotCreateIndependentBuckets() throws Exception {
        for (int request = 0; request < 20; request++) {
            mockMvc.perform(get("/api/events/1")
                            .header("X-Forwarded-For", "198.51.100." + request)
                            .with(mock -> {
                                mock.setRemoteAddr("203.0.113.10");
                                return mock;
                            }))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/events/1")
                        .header("X-Forwarded-For", "192.0.2.99")
                        .with(mock -> {
                            mock.setRemoteAddr("203.0.113.10");
                            return mock;
                        }))
                .andExpect(status().isTooManyRequests());
    }

    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        Clock phase12Clock() {
            return Clock.fixed(
                    Instant.parse("2026-07-24T00:00:00.100Z"), ZoneOffset.UTC);
        }
    }
}
