package com.stageflow.ticketing.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stageflow.ticketing.dto.ReservationCreateRequest;
import com.stageflow.ticketing.dto.ReservationDetailResponse;
import com.stageflow.ticketing.dto.ReservationResponse;
import com.stageflow.ticketing.exception.ErrorCode;
import com.stageflow.ticketing.exception.GlobalExceptionHandler;
import com.stageflow.ticketing.exception.StageFlowException;
import com.stageflow.ticketing.service.ReservationService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReservationController.class)
@Import(GlobalExceptionHandler.class)
class ReservationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ReservationService reservationService;

    @Test
    void createReservation_returnsCreatedResponse() throws Exception {
        ReservationResponse response = new ReservationResponse(
                40L,
                1L,
                30L,
                "PENDING",
                LocalDateTime.of(2026, 3, 19, 10, 0)
        );
        when(reservationService.createReservation(eq(new ReservationCreateRequest(30L, 1L)), eq("queue-token")))
                .thenReturn(response);

        mockMvc.perform(post("/reservations")
                        .contentType(APPLICATION_JSON)
                        .header("X-Queue-Token", "queue-token")
                        .content(objectMapper.writeValueAsString(new ReservationCreateRequest(30L, 1L))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationId").value(40L))
                .andExpect(jsonPath("$.reservationStatus").value("PENDING"));
    }

    @Test
    void confirmReservation_returnsConfirmedResponse() throws Exception {
        ReservationResponse response = new ReservationResponse(
                40L,
                1L,
                30L,
                "CONFIRMED",
                LocalDateTime.of(2026, 3, 19, 10, 0)
        );
        when(reservationService.confirmPayment(40L)).thenReturn(response);

        mockMvc.perform(post("/reservations/40/confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.seatId").value(30L));

        verify(reservationService).confirmPayment(40L);
    }

    @Test
    void getReservationDetail_returnsReservationPayload() throws Exception {
        ReservationDetailResponse response = new ReservationDetailResponse(
                40L,
                1L,
                "Test User",
                10L,
                "StageFlow Concert",
                20L,
                LocalDateTime.of(2026, 4, 10, 19, 0),
                30L,
                "A-01",
                "SOLD",
                "CONFIRMED",
                LocalDateTime.of(2026, 3, 19, 10, 0)
        );
        when(reservationService.getReservationDetail(40L)).thenReturn(response);

        mockMvc.perform(get("/reservations/40"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationId").value(40L))
                .andExpect(jsonPath("$.reservationStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.seatStatus").value("SOLD"));
    }

    @Test
    void confirmReservation_returnsConflictWhenAlreadyConfirmed() throws Exception {
        when(reservationService.confirmPayment(40L))
                .thenThrow(new StageFlowException(ErrorCode.RESERVATION_ALREADY_CONFIRMED));

        mockMvc.perform(post("/reservations/40/confirm"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_ALREADY_CONFIRMED"));
    }
}
