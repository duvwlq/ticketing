package com.stageflow.ticketing.service;

import static org.mockito.ArgumentMatchers.any;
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
class SeatCacheEvictionTest {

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

    private Reservation reservation;
    private Seat seat;
    private User user;
    private RedisLockService.LockHandle lockHandle;

    @BeforeEach
    void setUp() {
        user = new User("Test User", "test@stageflow.com", "password", Role.USER);
        ReflectionTestUtils.setField(user, "id", 1L);

        Event event = new Event("StageFlow Concert", "Blue Square Hall", "Seat cache eviction test event");
        ReflectionTestUtils.setField(event, "id", 10L);

        Schedule schedule = new Schedule(event, LocalDateTime.of(2026, 4, 10, 19, 0));
        ReflectionTestUtils.setField(schedule, "id", 20L);

        seat = new Seat(schedule, "A-01", BigDecimal.valueOf(120000), SeatStatus.AVAILABLE);
        ReflectionTestUtils.setField(seat, "id", 30L);

        reservation = new Reservation(user, seat, ReservationStatus.PENDING, LocalDateTime.now());
        ReflectionTestUtils.setField(reservation, "id", 40L);

        lockHandle = new RedisLockService.LockHandle("seat_lock:30", "lock-owner", 30L);
        when(cacheManager.getCache("scheduleSeats")).thenReturn(cache);
    }

    @Test
    void createReservation_evictsSeatCache() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(seatRepository.findWithScheduleById(30L)).thenReturn(Optional.of(seat));
        when(queueTokenValidator.isValid(10L, 1L, "valid-token")).thenReturn(true);
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 40L);
            return saved;
        });

        reservationService.createReservation(new ReservationCreateRequest(30L, 1L), "valid-token");

        verify(cache).evict(20L);
    }

    @Test
    void cancelReservation_evictsSeatCache() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(reservationRepository.findWithDetailsById(40L)).thenReturn(Optional.of(reservation));
        seat.reserve();

        reservationService.cancelReservation(40L);

        verify(cache).evict(20L);
    }

    @Test
    void expiration_evictsSeatCache() {
        when(redisLockService.acquireSeatLock(30L)).thenReturn(lockHandle);
        when(reservationRepository.findByReservedAtBefore(any(LocalDateTime.class))).thenReturn(java.util.List.of(reservation));
        seat.reserve();

        reservationService.expireOldReservations(LocalDateTime.now().minusMinutes(10));

        verify(cache).evict(20L);
    }
}
