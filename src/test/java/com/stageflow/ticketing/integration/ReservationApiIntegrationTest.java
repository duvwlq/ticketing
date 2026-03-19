package com.stageflow.ticketing.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stageflow.ticketing.domain.Event;
import com.stageflow.ticketing.domain.Seat;
import com.stageflow.ticketing.domain.SeatStatus;
import com.stageflow.ticketing.domain.User;
import com.stageflow.ticketing.queue.QueueTokenValidator;
import com.stageflow.ticketing.repository.EventRepository;
import com.stageflow.ticketing.repository.ReservationRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import com.stageflow.ticketing.repository.UserRepository;
import com.stageflow.ticketing.service.RedisLockService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class ReservationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @MockBean
    private QueueTokenValidator queueTokenValidator;

    @MockBean
    private RedisLockService redisLockService;

    @MockBean
    private CacheManager cacheManager;

    @MockBean
    private Cache cache;

    private Long userId;
    private Long seatId;

    @BeforeEach
    void setUp() {
        reservationRepository.deleteAll();

        List<Seat> seats = seatRepository.findAll();
        seats.forEach(Seat::makeAvailable);
        seatRepository.saveAll(seats);

        User user = userRepository.findAll().stream()
                .findFirst()
                .orElseThrow();
        Event event = eventRepository.findAll().stream()
                .findFirst()
                .orElseThrow();
        Long scheduleId = event.getSchedules().stream()
                .findFirst()
                .orElseThrow()
                .getId();
        Seat seat = seatRepository.findByScheduleIdOrderBySeatNumberAsc(scheduleId).stream()
                .findFirst()
                .orElseThrow();

        userId = user.getId();
        seatId = seat.getId();

        when(queueTokenValidator.isValid(anyLong(), anyLong(), anyString())).thenReturn(true);
        when(redisLockService.acquireSeatLock(anyLong())).thenAnswer(invocation -> {
            Long lockedSeatId = invocation.getArgument(0, Long.class);
            return new RedisLockService.LockHandle("seat_lock:" + lockedSeatId, "test-lock", 30L);
        });
        doNothing().when(redisLockService).releaseSeatLock(any());
        when(cacheManager.getCache(anyString())).thenReturn(cache);
    }

    @Test
    void confirmReservationEndpoint_updatesReservationAndSeatStates() throws Exception {
        Long reservationId = createReservation();

        mockMvc.perform(post("/reservations/{reservationId}/confirm", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationId").value(reservationId))
                .andExpect(jsonPath("$.reservationStatus").value("CONFIRMED"));

        Seat seat = seatRepository.findById(seatId).orElseThrow();
        var reservation = reservationRepository.findWithDetailsById(reservationId).orElseThrow();

        assertThat(seat.getStatus()).isEqualTo(SeatStatus.SOLD);
        assertThat(reservation.getStatus().name()).isEqualTo("CONFIRMED");
    }

    @Test
    void getReservationDetailEndpoint_returnsConfirmedReservationState() throws Exception {
        Long reservationId = createReservation();
        mockMvc.perform(post("/reservations/{reservationId}/confirm", reservationId))
                .andExpect(status().isOk());

        mockMvc.perform(get("/reservations/{reservationId}", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationId").value(reservationId))
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.seatId").value(seatId))
                .andExpect(jsonPath("$.reservationStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.seatStatus").value("SOLD"));
    }

    @Test
    void getUserReservationsEndpoint_includesConfirmedReservation() throws Exception {
        Long reservationId = createReservation();
        mockMvc.perform(post("/reservations/{reservationId}/confirm", reservationId))
                .andExpect(status().isOk());

        mockMvc.perform(get("/users/{userId}/reservations", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reservationId").value(reservationId))
                .andExpect(jsonPath("$[0].reservationStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$[0].seatStatus").value("SOLD"));
    }

    private Long createReservation() throws Exception {
        MvcResult result = mockMvc.perform(post("/reservations")
                        .contentType(APPLICATION_JSON)
                        .header("X-Queue-Token", "integration-token")
                        .content(objectMapper.writeValueAsString(new CreateReservationRequest(seatId, userId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationStatus").value("PENDING"))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("reservationId").asLong();
    }

    private record CreateReservationRequest(Long seatId, Long userId) {
    }
}
