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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@WithUserDetails("user11")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class QueueApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createsAndReadsWaitingQueueEntryAndRejectsDuplicate() throws Exception {
        String body = mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventId").value(1))
                .andExpect(jsonPath("$.userId").value(11))
                .andExpect(jsonPath("$.position").isNumber())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.allowed").value(false))
                .andExpect(jsonPath("$.expiresAt").exists())
                .andReturn().getResponse().getContentAsString();

        String token = JsonPath.read(body, "$.token");
        mockMvc.perform(get("/api/queue/entries/{token}", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value(token))
                .andExpect(jsonPath("$.status").value("WAITING"));

        mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ACTIVE_QUEUE_ENTRY"));
    }

    @Test
    void rejectsUnknownEventAndIgnoresInjectedUserId() throws Exception {
        mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 999}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));

        mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1, "userId": 999}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(11));
    }

    @Test
    void returnsNotFoundForUnknownToken() throws Exception {
        mockMvc.perform(get("/api/queue/entries/unknown-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("QUEUE_ENTRY_NOT_FOUND"));
    }

    @Test
    void hidesWrongOwnerTokenWithoutChangingItsState() throws Exception {
        String body = mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");

        mockMvc.perform(get("/api/queue/entries/{token}", token)
                        .with(httpBasic("user12", "stageflow-user")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("QUEUE_ENTRY_NOT_FOUND"));

        mockMvc.perform(get("/api/queue/entries/{token}", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"));
    }

    @Test
    void returnsCommonInvalidRequestResponseForValidationAndMalformedJson() throws Exception {
        mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("Request is invalid"))
                .andExpect(jsonPath("$.timestamp").exists());

        mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{broken-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void doesNotExposeDemoControlWithoutDemoProfile() throws Exception {
        mockMvc.perform(post("/api/demo/events/1/admit")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/demo/reservations/expire")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isNotFound());
    }
}
