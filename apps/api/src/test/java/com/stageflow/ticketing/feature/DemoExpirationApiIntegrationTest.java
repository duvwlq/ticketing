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

@SpringBootTest(properties = "ticketing.reservation-hold-duration=PT0.001S")
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "demo", "identity-harness"})
@WithUserDetails("user13")
class DemoExpirationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void expiresPendingReservationAndRestoresSeatThroughDemoControl() throws Exception {
        String queueEntry = mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(queueEntry, "$.token");

        mockMvc.perform(post("/api/demo/events/1/admit").queryParam("limit", "1")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedTokens[0]").value(token));

        mockMvc.perform(post("/api/reservations")
                        .header("X-Queue-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 303}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.seatStatus").value("HELD"));

        mockMvc.perform(post("/api/demo/reservations/expire")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiredCount").value(1))
                .andExpect(jsonPath("$.expiredReservationIds[0]").value(901));

        mockMvc.perform(get("/api/reservations/901"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED"))
                .andExpect(jsonPath("$.seatStatus").value("AVAILABLE"));
        mockMvc.perform(get("/api/schedules/101/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[2].status").value("AVAILABLE"));
    }
}
