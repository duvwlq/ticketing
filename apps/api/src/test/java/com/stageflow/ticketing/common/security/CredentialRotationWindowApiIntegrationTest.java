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
class CredentialRotationWindowApiIntegrationTest {

    private static final RotatingPasswordEncoder ENCODER = new RotatingPasswordEncoder();
    private static final String CURRENT_HASH = ENCODER.encode("current-user-credential");
    private static final String PREVIOUS_HASH = ENCODER.encode("previous-user-credential");

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void rotationProperties(DynamicPropertyRegistry registry) {
        registry.add("ticketing.security.user-password-hash", () -> CURRENT_HASH);
        registry.add("ticketing.security.user-previous-password-hash", () -> PREVIOUS_HASH);
    }

    @Test
    void acceptsCurrentAndPreviousCredentialDuringExplicitOverlap() throws Exception {
        assertAuthenticated("current-user-credential");
        assertAuthenticated("previous-user-credential");
    }

    private void assertAuthenticated(String password) throws Exception {
        mockMvc.perform(get("/api/reservations/999999")
                        .with(httpBasic("user11", password)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }
}
