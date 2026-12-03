package com.stageflow.ticketing.feature;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stageflow.ticketing.feature.member.CapturingVerificationDelivery;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "identity-harness"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class MemberLifecycleApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CapturingVerificationDelivery delivery;

    @Test
    void operatorProvisionsAndPublicEndpointConsumesTokenExactlyOnce() throws Exception {
        String response = mockMvc.perform(post("/api/admin/members")
                        .with(httpBasic("operator", "stageflow-operator"))
                        .contentType("application/json")
                        .content("""
                                {
                                  "subject": "phase10-api-user",
                                  "name": "Phase Ten",
                                  "email": "Phase10.API@Example.com"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.email").isEmpty())
                .andExpect(jsonPath("$.pendingEmail").value("phase10.api@example.com"))
                .andReturn().getResponse().getContentAsString();

        JsonNode member = objectMapper.readTree(response);
        long memberId = member.get("memberId").asLong();
        String rawToken = delivery.latestFor(memberId).orElseThrow().rawToken();

        mockMvc.perform(post("/api/members/verifications/consume")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(java.util.Map.of("token", rawToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.email").value("phase10.api@example.com"))
                .andExpect(jsonPath("$.pendingEmail").isEmpty());

        mockMvc.perform(post("/api/members/verifications/consume")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(java.util.Map.of("token", rawToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VERIFICATION_TOKEN_INVALID"));
    }

    @Test
    void rejectsUnknownActorAndNonOperatorProvisioning() throws Exception {
        String body = """
                {"subject":"forbidden-user","name":"Forbidden","email":"forbidden@example.com"}
                """;

        mockMvc.perform(post("/api/admin/members")
                        .with(httpBasic("user11", "stageflow-user"))
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(post("/api/admin/members")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
