package com.stageflow.ticketing.feature;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "demo", "identity-harness"})
@WithUserDetails("user11")
class PathValidationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rejectsZeroAndNegativeNumericPathIdsUsingInvalidRequestContract() throws Exception {
        for (long invalidId : List.of(0L, -1L)) {
            assertInvalid(get("/api/events/{eventId}", invalidId));
            assertInvalid(get("/api/schedules/{scheduleId}/seats", invalidId));
            assertInvalid(get("/api/reservations/{reservationId}", invalidId));
            assertInvalid(post("/api/reservations/{reservationId}/cancel", invalidId));
            assertInvalid(post("/api/demo/events/{eventId}/admit", invalidId)
                    .with(httpBasic("operator", "stageflow-operator")));
        }
    }

    @Test
    void keepsNotFoundContractsForUnknownPositivePathIds() throws Exception {
        assertNotFound(get("/api/events/999"), "EVENT_NOT_FOUND");
        assertNotFound(get("/api/schedules/999/seats"), "SCHEDULE_NOT_FOUND");
        assertNotFound(get("/api/reservations/999"), "RESERVATION_NOT_FOUND");
        assertNotFound(post("/api/reservations/999/cancel"), "RESERVATION_NOT_FOUND");
        assertNotFound(post("/api/demo/events/999/admit")
                .with(httpBasic("operator", "stageflow-operator")), "EVENT_NOT_FOUND");
    }

    private void assertInvalid(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("Request is invalid"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    private void assertNotFound(MockHttpServletRequestBuilder request, String code) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
