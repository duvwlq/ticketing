package com.stageflow.ticketing.common.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "identity-harness"})
class CredentialRevocationApiIntegrationTest {

    private static final RotatingPasswordEncoder ENCODER = new RotatingPasswordEncoder();
    private static final String CURRENT_HASH = ENCODER.encode("current-user-credential");

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void rotationProperties(DynamicPropertyRegistry registry) {
        registry.add("ticketing.security.user-password-hash", () -> CURRENT_HASH);
        registry.add("ticketing.security.user-previous-password-hash", () -> "");
    }

    @Test
    void rejectsPreviousCredentialAfterRevocationAndKeepsCurrentCredentialActive() throws Exception {
        mockMvc.perform(get("/api/reservations/999999")
                        .with(httpBasic("user11", "current-user-credential")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));

        mockMvc.perform(get("/api/reservations/999999")
                        .with(httpBasic("user11", "previous-user-credential")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
