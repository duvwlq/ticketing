package com.stageflow.ticketing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.stageflow.ticketing.domain.Event;
import com.stageflow.ticketing.domain.Reservation;
import com.stageflow.ticketing.domain.Role;
import com.stageflow.ticketing.domain.Schedule;
import com.stageflow.ticketing.domain.Seat;
import com.stageflow.ticketing.domain.SeatStatus;
import com.stageflow.ticketing.domain.User;
import com.stageflow.ticketing.dto.ReservationCreateRequest;
import com.stageflow.ticketing.dto.ReservationResponse;
import com.stageflow.ticketing.exception.ErrorCode;
import com.stageflow.ticketing.exception.StageFlowException;
import com.stageflow.ticketing.queue.QueueTokenValidator;
import com.stageflow.ticketing.repository.ReservationRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import com.stageflow.ticketing.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ReservationQueueTokenValidationTest {

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private SeatRepository seatRepository;

    @Mock
    private RedisLockService redisLockService;

    @Mock
    private CacheManager cacheManager;

    @Mock
    private Cache cache;

    @Mock
    private QueueTokenValidator queueTokenValidator;

    @InjectMocks
    private ReservationService reservationService;

    private User user;
    private Seat seat;
    private RedisLockService.LockHandle lockHandle;

    @BeforeEach
    void setUp() {
        user = new User("Test User", "test@stageflow.com", "password", Role.USER);
        ReflectionTestUtils.setField(user, "id", 1L);

        Event event = new Event("StageFlow Concert", "Blue Square Hall", "Queue token validation test event");
        ReflectionTestUtils.setField(event, "id", 10L);

        Schedule schedule = new Schedule(event, LocalDateTime.of(2026, 4, 10, 19, 0));
        ReflectionTestUtils.setField(schedule, "id", 20L);

        seat = new Seat(schedule, "A-01", BigDecimal.valueOf(120000), SeatStatus.AVAILABLE);
        ReflectionTestUtils.setField(seat, "id", 30L);

        lockHandle = new RedisLockService.LockHandle("seat_lock:30", "lock-owner", 30L);
        lenient().when(cacheManager.getCache("scheduleSeats")).thenReturn(cache);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(seatRepository.findWithScheduleById(30L)).thenReturn(Optional.of(seat));
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
    }

    @Test
    void validQueueToken_allowsReservationFlow() {
        when(queueTokenValidator.isValid(10L, 1L, "valid-token")).thenReturn(true);
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 40L);
            return saved;
        });

        ReservationResponse response = reservationService.createReservation(
                new ReservationCreateRequest(30L, 1L),
                "valid-token"
        );

        assertThat(response.reservationId()).isEqualTo(40L);
        assertThat(response.reservationStatus()).isEqualTo("PENDING");
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.RESERVED);
    }

    @Test
    void invalidQueueToken_rejectsReservationFlow() {
        when(queueTokenValidator.isValid(10L, 1L, "invalid-token")).thenReturn(false);

        assertThatThrownBy(() -> reservationService.createReservation(
                new ReservationCreateRequest(30L, 1L),
                "invalid-token"
        ))
                .isInstanceOf(StageFlowException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_QUEUE_TOKEN);

        assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    void expiredQueueToken_rejectsReservationFlow() {
        when(queueTokenValidator.isValid(10L, 1L, "expired-token")).thenReturn(false);

        assertThatThrownBy(() -> reservationService.createReservation(
                new ReservationCreateRequest(30L, 1L),
                "expired-token"
        ))
                .isInstanceOf(StageFlowException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_QUEUE_TOKEN);

        assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
    }
}


