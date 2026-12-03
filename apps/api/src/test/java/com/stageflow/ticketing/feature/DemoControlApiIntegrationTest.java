package com.stageflow.ticketing.feature;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "demo", "identity-harness"})
@WithUserDetails("user13")
class DemoControlApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void admitsWaitingEntryThroughDemoProfileOnlyControl() throws Exception {
        String created = mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(created, "$.token");

        mockMvc.perform(post("/api/demo/events/1/admit").queryParam("limit", "1")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(1))
                .andExpect(jsonPath("$.allowedCount").value(1))
                .andExpect(jsonPath("$.allowedTokens[0]").value(token));

        mockMvc.perform(get("/api/queue/entries/{token}", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ALLOWED"))
                .andExpect(jsonPath("$.allowed").value(true));
    }

    @Test
    void validatesAdmissionLimit() throws Exception {
        mockMvc.perform(post("/api/demo/events/1/admit").queryParam("limit", "11")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void runsReservationExpirationJobThroughDemoProfileOnlyControl() throws Exception {
        mockMvc.perform(post("/api/demo/reservations/expire")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedAt").exists())
                .andExpect(jsonPath("$.expiredCount").value(0))
                .andExpect(jsonPath("$.expiredReservationIds").isArray());
    }
}
