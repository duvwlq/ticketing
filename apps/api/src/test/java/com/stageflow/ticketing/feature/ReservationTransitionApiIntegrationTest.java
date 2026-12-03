package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WithUserDetails("user11")
class ReservationTransitionApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private QueueEntryService queueEntryService;

    @Autowired
    private QueueEntryRepository queueEntryRepository;

    @Autowired
    private ReservationCreationService reservationCreationService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Test
    void directConfirmationEndpointIsNotExposed() throws Exception {
        Reservation reservation = createPendingReservation();

        mockMvc.perform(post("/api/reservations/{reservationId}/confirm", reservation.id()))
                .andExpect(status().isNotFound());

        assertThat(reservationRepository.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.PENDING);
        mockMvc.perform(get("/api/schedules/101/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("HELD"));
        mockMvc.perform(get("/api/reservations/{reservationId}", reservation.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.seatStatus").value("HELD"));
    }

    @Test
    void cancelsPendingReservationAndReleasesSeat() throws Exception {
        Reservation reservation = createPendingReservation();

        mockMvc.perform(post("/api/reservations/{reservationId}/cancel", reservation.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationId").value(reservation.id()))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.seatStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$.cancelledAt").exists());

        assertThat(reservationRepository.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.CANCELLED);
        mockMvc.perform(get("/api/schedules/101/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"));
        mockMvc.perform(get("/api/reservations/{reservationId}", reservation.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.seatStatus").value("AVAILABLE"));

        mockMvc.perform(post("/api/reservations/{reservationId}/cancel", reservation.id()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_CANCELABLE"));
    }

    @Test
    void returnsNotFoundForUnknownReservation() throws Exception {
        mockMvc.perform(post("/api/reservations/999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
        mockMvc.perform(get("/api/reservations/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }

    @Test
    void hidesReservationFromWrongOwnerWithoutChangingReservationOrSeat() throws Exception {
        Reservation reservation = createPendingReservation();

        mockMvc.perform(get("/api/reservations/{reservationId}", reservation.id())
                        .with(httpBasic("user12", "stageflow-user")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
        mockMvc.perform(post("/api/reservations/{reservationId}/cancel", reservation.id())
                        .with(httpBasic("user12", "stageflow-user")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));

        assertThat(reservationRepository.findById(reservation.id()).orElseThrow().status())
                .isEqualTo(ReservationStatus.PENDING);
        mockMvc.perform(get("/api/schedules/101/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("HELD"));
    }

    private Reservation createPendingReservation() {
        QueueEntry waiting = queueEntryService.enter(1L, 11L);
        QueueEntry allowed = queueEntryRepository.changeStatus(
                waiting.token(),
                QueueEntryStatus.WAITING,
                QueueEntryStatus.ALLOWED
        ).orElseThrow();
        return reservationCreationService.create(allowed.token(), 11L, 301L);
    }
}
