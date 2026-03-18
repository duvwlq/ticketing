package com.stageflow.ticketing.service;

import com.stageflow.ticketing.domain.Reservation;
import com.stageflow.ticketing.domain.ReservationStatus;
import com.stageflow.ticketing.domain.Seat;
import com.stageflow.ticketing.domain.SeatStatus;
import com.stageflow.ticketing.domain.User;
import com.stageflow.ticketing.dto.ReservationCreateRequest;
import com.stageflow.ticketing.dto.ReservationDetailResponse;
import com.stageflow.ticketing.dto.ReservationResponse;
import com.stageflow.ticketing.dto.ReservationSummaryResponse;
import com.stageflow.ticketing.exception.ErrorCode;
import com.stageflow.ticketing.exception.StageFlowException;
import com.stageflow.ticketing.queue.QueueTokenValidator;
import com.stageflow.ticketing.repository.ReservationRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import com.stageflow.ticketing.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationService {

    private static final String SCHEDULE_SEATS_CACHE = "scheduleSeats";

    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final SeatRepository seatRepository;
    private final RedisLockService redisLockService;
    private final CacheManager cacheManager;
    private final QueueTokenValidator queueTokenValidator;

    @Transactional
    public ReservationResponse createReservation(ReservationCreateRequest request, String queueToken) {
        RedisLockService.LockHandle lockHandle = redisLockService.acquireSeatLock(request.seatId());
        if (lockHandle == null) {
            throw new StageFlowException(ErrorCode.SEAT_LOCKED);
        }

        try {
            User user = userRepository.findById(request.userId())
                    .orElseThrow(() -> new StageFlowException(ErrorCode.USER_NOT_FOUND));

            Seat seat = seatRepository.findWithScheduleById(request.seatId())
                    .orElseThrow(() -> new StageFlowException(ErrorCode.SEAT_NOT_FOUND));

            validateQueueToken(seat, user, queueToken);

            if (seat.getStatus() != SeatStatus.AVAILABLE) {
                throw new StageFlowException(ErrorCode.SEAT_ALREADY_RESERVED);
            }

            Reservation reservation = new Reservation(
                    user,
                    seat,
                    ReservationStatus.PENDING,
                    LocalDateTime.now()
            );

            seat.reserve();
            Reservation savedReservation = reservationRepository.save(reservation);
            evictSeatCache(savedReservation.getSeat().getSchedule().getId());

            return new ReservationResponse(
                    savedReservation.getId(),
                    savedReservation.getUser().getId(),
                    savedReservation.getSeat().getId(),
                    savedReservation.getStatus().name(),
                    savedReservation.getReservedAt()
            );
        } finally {
            redisLockService.releaseSeatLock(lockHandle);
        }
    }

    @Transactional
    public ReservationResponse confirmPayment(Long reservationId) {
        Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(() -> new StageFlowException(ErrorCode.RESERVATION_NOT_FOUND));

        RedisLockService.LockHandle lockHandle = redisLockService.acquireSeatLock(reservation.getSeat().getId());
        if (lockHandle == null) {
            throw new StageFlowException(ErrorCode.SEAT_LOCKED);
        }

        try {
            if (reservation.getStatus() == ReservationStatus.CANCELLED) {
                throw new StageFlowException(ErrorCode.RESERVATION_ALREADY_CANCELLED);
            }
            if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
                throw new StageFlowException(ErrorCode.RESERVATION_ALREADY_CONFIRMED);
            }

            reservation.confirm();
            reservation.getSeat().markSold();
            evictSeatCache(reservation.getSeat().getSchedule().getId());

            return new ReservationResponse(
                    reservation.getId(),
                    reservation.getUser().getId(),
                    reservation.getSeat().getId(),
                    reservation.getStatus().name(),
                    reservation.getReservedAt()
            );
        } finally {
            redisLockService.releaseSeatLock(lockHandle);
        }
    }

    @Transactional
    public ReservationResponse failPayment(Long reservationId) {
        Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(() -> new StageFlowException(ErrorCode.RESERVATION_NOT_FOUND));

        RedisLockService.LockHandle lockHandle = redisLockService.acquireSeatLock(reservation.getSeat().getId());
        if (lockHandle == null) {
            throw new StageFlowException(ErrorCode.SEAT_LOCKED);
        }

        try {
            if (reservation.getStatus() == ReservationStatus.CANCELLED) {
                throw new StageFlowException(ErrorCode.RESERVATION_ALREADY_CANCELLED);
            }
            if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
                throw new StageFlowException(ErrorCode.RESERVATION_ALREADY_CONFIRMED);
            }

            reservation.cancel();
            reservation.getSeat().makeAvailable();
            evictSeatCache(reservation.getSeat().getSchedule().getId());

            return new ReservationResponse(
                    reservation.getId(),
                    reservation.getUser().getId(),
                    reservation.getSeat().getId(),
                    reservation.getStatus().name(),
                    reservation.getReservedAt()
            );
        } finally {
            redisLockService.releaseSeatLock(lockHandle);
        }
    }

    @Transactional
    public ReservationResponse cancelReservation(Long reservationId) {
        Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(() -> new StageFlowException(ErrorCode.RESERVATION_NOT_FOUND));

        RedisLockService.LockHandle lockHandle = redisLockService.acquireSeatLock(reservation.getSeat().getId());
        if (lockHandle == null) {
            throw new StageFlowException(ErrorCode.SEAT_LOCKED);
        }

        try {
            if (reservation.getStatus() == ReservationStatus.CANCELLED) {
                throw new StageFlowException(ErrorCode.RESERVATION_ALREADY_CANCELLED);
            }

            reservation.cancel();
            if (reservation.getSeat().getStatus() == SeatStatus.RESERVED) {
                reservation.getSeat().makeAvailable();
            }
            evictSeatCache(reservation.getSeat().getSchedule().getId());

            return new ReservationResponse(
                    reservation.getId(),
                    reservation.getUser().getId(),
                    reservation.getSeat().getId(),
                    reservation.getStatus().name(),
                    reservation.getReservedAt()
            );
        } finally {
            redisLockService.releaseSeatLock(lockHandle);
        }
    }

    @Transactional
    public void expireOldReservations(LocalDateTime cutoffTime) {
        List<Reservation> candidates = reservationRepository.findByReservedAtBefore(cutoffTime);

        for (Reservation reservation : candidates) {
            boolean expirable = reservation.getStatus() == ReservationStatus.PENDING
                    || reservation.getSeat().getStatus() == SeatStatus.RESERVED;

            if (!expirable) {
                continue;
            }

            RedisLockService.LockHandle lockHandle = redisLockService.acquireSeatLock(reservation.getSeat().getId());
            if (lockHandle == null) {
                continue;
            }

            try {
                boolean stillExpirable = reservation.getStatus() == ReservationStatus.PENDING
                        || reservation.getSeat().getStatus() == SeatStatus.RESERVED;

                if (!stillExpirable || reservation.getStatus() == ReservationStatus.CANCELLED) {
                    continue;
                }

                reservation.cancel();
                if (reservation.getSeat().getStatus() == SeatStatus.RESERVED) {
                    reservation.getSeat().makeAvailable();
                }
                evictSeatCache(reservation.getSeat().getSchedule().getId());
            } finally {
                redisLockService.releaseSeatLock(lockHandle);
            }
        }
    }

    public ReservationDetailResponse getReservationDetail(Long reservationId) {
        Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(() -> new StageFlowException(ErrorCode.RESERVATION_NOT_FOUND));

        return new ReservationDetailResponse(
                reservation.getId(),
                reservation.getUser().getId(),
                reservation.getUser().getName(),
                reservation.getSeat().getSchedule().getEvent().getId(),
                reservation.getSeat().getSchedule().getEvent().getTitle(),
                reservation.getSeat().getSchedule().getId(),
                reservation.getSeat().getSchedule().getStartAt(),
                reservation.getSeat().getId(),
                reservation.getSeat().getSeatNumber(),
                reservation.getSeat().getStatus().name(),
                reservation.getStatus().name(),
                reservation.getReservedAt()
        );
    }

    public List<ReservationSummaryResponse> getUserReservations(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new StageFlowException(ErrorCode.USER_NOT_FOUND);
        }

        return reservationRepository.findByUserIdOrderByReservedAtDesc(userId).stream()
                .map(reservation -> new ReservationSummaryResponse(
                        reservation.getId(),
                        reservation.getSeat().getId(),
                        reservation.getSeat().getSeatNumber(),
                        reservation.getSeat().getSchedule().getId(),
                        reservation.getSeat().getSchedule().getStartAt(),
                        reservation.getStatus().name(),
                        reservation.getSeat().getStatus().name(),
                        reservation.getReservedAt()
                ))
                .toList();
    }

    private void validateQueueToken(Seat seat, User user, String queueToken) {
        Long eventId = seat.getSchedule().getEvent().getId();
        if (!queueTokenValidator.isValid(eventId, user.getId(), queueToken)) {
            throw new StageFlowException(ErrorCode.INVALID_QUEUE_TOKEN);
        }
    }

    private void evictSeatCache(Long scheduleId) {
        Cache cache = cacheManager.getCache(SCHEDULE_SEATS_CACHE);
        if (cache != null) {
            cache.evict(scheduleId);
        }
    }
}
