package com.stageflow.ticketing.feature;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ReadApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsEventListUsingContractSchema() throws Exception {
        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].title").value("StageFlow Live"))
                .andExpect(jsonPath("$[0].venue").value("Seoul Arena"))
                .andExpect(jsonPath("$[0].bookingOpenAt").value("2026-07-01T10:00:00Z"))
                .andExpect(jsonPath("$[0].bookingCloseAt").value("2026-07-05T10:00:00Z"));
    }

    @Test
    void returnsEventDetailWithSchedules() throws Exception {
        mockMvc.perform(get("/api/events/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.schedules[0].id").value(101))
                .andExpect(jsonPath("$.schedules[0].startsAt").value("2026-07-01T19:00:00Z"))
                .andExpect(jsonPath("$.schedules[0].bookingStartAt").value("2026-07-01T10:00:00Z"));
    }

    @Test
    void returnsEventNotFoundUsingErrorContract() throws Exception {
        mockMvc.perform(get("/api/events/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Event not found"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void returnsTenCanonicalSeats() throws Exception {
        mockMvc.perform(get("/api/schedules/101/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0].id").value(301))
                .andExpect(jsonPath("$[0].seatNumber").value("A-01"))
                .andExpect(jsonPath("$[0].grade").value("VIP"))
                .andExpect(jsonPath("$[0].price").value(120000))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[9].seatNumber").value("A-10"));
    }

    @Test
    void returnsScheduleNotFoundUsingErrorContract() throws Exception {
        mockMvc.perform(get("/api/schedules/999/seats"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SCHEDULE_NOT_FOUND"));
    }

    @Test
    void returnsInvalidRequestForPathTypeMismatch() throws Exception {
        mockMvc.perform(get("/api/events/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("Request is invalid"))
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
