package com.stageflow.ticketing.feature;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "demo", "identity-harness"})
class SecurityApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void keepsReadAndHealthSurfacesPublic() throws Exception {
        for (MockHttpServletRequestBuilder request : List.of(
                get("/api/events"),
                get("/api/events/1"),
                get("/api/schedules/101/seats"),
                get("/api/health"),
                get("/actuator/health/liveness"),
                get("/actuator/health/readiness")
        )) {
            mockMvc.perform(request).andExpect(status().isOk());
        }
    }

    @Test
    void rejectsMissingOrInvalidCredentialsUsingCommonErrorContract() throws Exception {
        assertUnauthenticated(post("/api/queue/entries"));
        assertUnauthenticated(get("/api/queue/entries/token"));
        assertUnauthenticated(post("/api/reservations"));
        assertUnauthenticated(get("/api/reservations/1"));
        assertUnauthenticated(post("/api/reservations/1/cancel"));
        assertUnauthenticated(post("/api/payments"));
        assertUnauthenticated(get("/api/payments/1"));
        assertUnauthenticated(post("/api/payments/1/cancel"));
        assertUnauthenticated(post("/api/demo/events/1/admit"));
        assertUnauthenticated(post("/api/demo/reservations/expire"));
        assertUnauthenticated(post("/api/queue/entries").with(httpBasic("user11", "wrong-password")));
    }

    @Test
    void allowsConfiguredUserCredentialToReachUserApi() throws Exception {
        mockMvc.perform(post("/api/queue/entries")
                        .with(httpBasic("user11", "stageflow-user"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(11));
    }

    @Test
    void separatesUserAndOperatorRoles() throws Exception {
        for (MockHttpServletRequestBuilder userRequest : List.of(
                post("/api/demo/events/1/admit"),
                post("/api/demo/reservations/expire")
        )) {
            assertAccessDenied(userRequest.with(httpBasic("user11", "stageflow-user")));
        }

        for (MockHttpServletRequestBuilder operatorRequest : List.of(
                post("/api/queue/entries"),
                get("/api/queue/entries/token"),
                post("/api/reservations"),
                get("/api/reservations/1"),
                post("/api/reservations/1/cancel"),
                post("/api/payments"),
                get("/api/payments/1"),
                post("/api/payments/1/cancel")
        )) {
            assertAccessDenied(operatorRequest.with(httpBasic("operator", "stageflow-operator")));
        }

        mockMvc.perform(post("/api/demo/events/1/admit")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/demo/reservations/expire")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isOk());
    }

    private void assertUnauthenticated(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("Authentication is required"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    private void assertAccessDenied(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.message").value("Access is denied"))
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
