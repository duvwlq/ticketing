package com.stageflow.ticketing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.stageflow.ticketing.domain.Event;
import com.stageflow.ticketing.domain.Reservation;
import com.stageflow.ticketing.domain.ReservationStatus;
import com.stageflow.ticketing.domain.Role;
import com.stageflow.ticketing.domain.Schedule;
import com.stageflow.ticketing.domain.Seat;
import com.stageflow.ticketing.domain.SeatStatus;
import com.stageflow.ticketing.domain.User;
import com.stageflow.ticketing.dto.ReservationCreateRequest;
import com.stageflow.ticketing.dto.ReservationDetailResponse;
import com.stageflow.ticketing.dto.ReservationResponse;
import com.stageflow.ticketing.dto.ReservationSummaryResponse;
import com.stageflow.ticketing.exception.StageFlowException;
import com.stageflow.ticketing.queue.QueueTokenValidator;
import com.stageflow.ticketing.repository.ReservationRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import com.stageflow.ticketing.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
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
class ReservationServiceFlowTest {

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
    private Event event;
    private Schedule schedule;
    private Seat seat;
    private Reservation reservation;
    private RedisLockService.LockHandle lockHandle;

    @BeforeEach
    void setUp() {
        user = new User("Test User", "test@stageflow.com", "password", Role.USER);
        ReflectionTestUtils.setField(user, "id", 1L);

        event = new Event("StageFlow Concert", "Blue Square Hall", "Test event");
        ReflectionTestUtils.setField(event, "id", 10L);

        schedule = new Schedule(event, LocalDateTime.of(2026, 4, 10, 19, 0));
        ReflectionTestUtils.setField(schedule, "id", 20L);

        seat = new Seat(schedule, "A-01", BigDecimal.valueOf(120000), SeatStatus.AVAILABLE);
        ReflectionTestUtils.setField(seat, "id", 30L);

        reservation = new Reservation(user, seat, ReservationStatus.PENDING, LocalDateTime.now());
        ReflectionTestUtils.setField(reservation, "id", 40L);

        lockHandle = new RedisLockService.LockHandle("seat_lock:30", "lock-owner", 30L);
        lenient().when(cacheManager.getCache("scheduleSeats")).thenReturn(cache);
    }

    @Test
    void createReservation_marksSeatReservedAndCreatesPendingReservation() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(seatRepository.findWithScheduleById(30L)).thenReturn(Optional.of(seat));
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
        verify(redisLockService).releaseSeatLock(lockHandle);
    }

    @Test
    void cancelReservation_changesReservationToCancelledAndSeatToAvailable() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(reservationRepository.findWithDetailsById(40L)).thenReturn(Optional.of(reservation));
        seat.reserve();

        ReservationResponse response = reservationService.cancelReservation(40L);

        assertThat(response.reservationStatus()).isEqualTo("CANCELLED");
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        verify(redisLockService).releaseSeatLock(lockHandle);
    }

    @Test
    void expireOldReservations_cancelsExpiredPendingReservationAndReleasesSeat() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(reservationRepository.findByReservedAtBefore(any(LocalDateTime.class))).thenReturn(List.of(reservation));
        seat.reserve();

        reservationService.expireOldReservations(LocalDateTime.now().minusMinutes(10));

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        verify(redisLockService).releaseSeatLock(lockHandle);
    }

    @Test
    void confirmPayment_marksReservationConfirmedAndSeatSold() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(reservationRepository.findWithDetailsById(40L)).thenReturn(Optional.of(reservation));
        seat.reserve();

        ReservationResponse response = reservationService.confirmPayment(40L);

        assertThat(response.reservationStatus()).isEqualTo("CONFIRMED");
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.SOLD);
        verify(redisLockService).releaseSeatLock(lockHandle);
    }

    @Test
    void confirmPayment_rejectsAlreadyConfirmedReservation() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(reservationRepository.findWithDetailsById(40L)).thenReturn(Optional.of(reservation));
        seat.markSold();
        reservation.confirm();

        assertThatThrownBy(() -> reservationService.confirmPayment(40L))
                .isInstanceOf(StageFlowException.class)
                .hasMessage("Reservation is already confirmed.");

        verify(redisLockService).releaseSeatLock(lockHandle);
    }

    @Test
    void confirmPayment_rejectsCancelledReservation() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(reservationRepository.findWithDetailsById(40L)).thenReturn(Optional.of(reservation));
        seat.makeAvailable();
        reservation.cancel();

        assertThatThrownBy(() -> reservationService.confirmPayment(40L))
                .isInstanceOf(StageFlowException.class)
                .hasMessage("Reservation is already cancelled.");

        verify(redisLockService).releaseSeatLock(lockHandle);
    }

    @Test
    void failPayment_cancelsReservationAndMakesSeatAvailableAgain() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(reservationRepository.findWithDetailsById(40L)).thenReturn(Optional.of(reservation));
        seat.reserve();

        ReservationResponse response = reservationService.failPayment(40L);

        assertThat(response.reservationStatus()).isEqualTo("CANCELLED");
        assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        verify(redisLockService).releaseSeatLock(lockHandle);
    }

    @Test
    void getUserReservations_returnsSimpleSummaryList() {
        when(userRepository.existsById(1L)).thenReturn(true);
        when(reservationRepository.findByUserIdOrderByReservedAtDesc(1L)).thenReturn(List.of(reservation));

        List<ReservationSummaryResponse> responses = reservationService.getUserReservations(1L);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).reservationId()).isEqualTo(40L);
        assertThat(responses.get(0).seatNumber()).isEqualTo("A-01");
        assertThat(responses.get(0).scheduleId()).isEqualTo(20L);
    }

    @Test
    void getReservationDetail_returnsDetailedReservationInfo() {
        when(reservationRepository.findWithDetailsById(40L)).thenReturn(Optional.of(reservation));

        ReservationDetailResponse response = reservationService.getReservationDetail(40L);

        assertThat(response.reservationId()).isEqualTo(40L);
        assertThat(response.userId()).isEqualTo(1L);
        assertThat(response.eventId()).isEqualTo(10L);
        assertThat(response.seatNumber()).isEqualTo("A-01");
    }
}
