package com.stageflow.ticketing.feature;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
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
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@WithUserDetails("user11")
class ReservationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private QueueEntryService queueEntryService;

    @Autowired
    private QueueEntryRepository queueEntryRepository;

    @Test
    void createsPendingReservationAndChangesSeatAndTokenTogether() throws Exception {
        QueueEntry waiting = queueEntryService.enter(1L, 11L);
        QueueEntry allowed = queueEntryRepository.changeStatus(
                waiting.token(),
                QueueEntryStatus.WAITING,
                QueueEntryStatus.ALLOWED
        ).orElseThrow();

        mockMvc.perform(post("/api/reservations")
                        .header("X-Queue-Token", allowed.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": 999, "seatId": 301}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationId").value(901))
                .andExpect(jsonPath("$.userId").value(11))
                .andExpect(jsonPath("$.seatId").value(301))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.seatStatus").value("HELD"))
                .andExpect(jsonPath("$.reservedAt").exists())
                .andExpect(jsonPath("$.expiresAt").exists());

        mockMvc.perform(get("/api/queue/entries/{token}", allowed.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONSUMED"));

        mockMvc.perform(get("/api/reservations/901"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationId").value(901))
                .andExpect(jsonPath("$.userId").value(11))
                .andExpect(jsonPath("$.seatId").value(301))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.seatStatus").value("HELD"));

        mockMvc.perform(get("/api/schedules/101/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("HELD"));

        mockMvc.perform(post("/api/reservations")
                        .header("X-Queue-Token", allowed.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 302}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("QUEUE_TOKEN_INVALID"));
    }

    @Test
    void rejectsMissingAndWaitingQueueTokens() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 302}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("QUEUE_TOKEN_MISSING"));

        QueueEntry waiting = queueEntryService.enter(1L, 11L);
        mockMvc.perform(post("/api/reservations")
                        .header("X-Queue-Token", waiting.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 302}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("QUEUE_ENTRY_NOT_ALLOWED"));
    }

    @Test
    void rejectsAnotherUsersQueueTokenWithoutChangingIt() throws Exception {
        QueueEntry waiting = queueEntryService.enter(1L, 12L);
        QueueEntry allowed = queueEntryRepository.changeStatus(
                waiting.token(),
                QueueEntryStatus.WAITING,
                QueueEntryStatus.ALLOWED
        ).orElseThrow();

        mockMvc.perform(post("/api/reservations")
                        .header("X-Queue-Token", allowed.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 302}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("QUEUE_TOKEN_SUBJECT_MISMATCH"));

        org.assertj.core.api.Assertions.assertThat(
                queueEntryRepository.findByToken(allowed.token()).orElseThrow().status())
                .isEqualTo(QueueEntryStatus.ALLOWED);
    }
}
