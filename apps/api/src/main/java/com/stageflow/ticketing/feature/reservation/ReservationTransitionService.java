package com.stageflow.ticketing.feature.reservation;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.member.MemberEligibilityPolicy;
import com.stageflow.ticketing.feature.seat.Seat;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ReservationTransitionService {

    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final Clock clock;
    private final ReservationTransactionExecutor transactionExecutor;
    private final MemberEligibilityPolicy eligibility;

    @Autowired
    public ReservationTransitionService(
            SeatRepository seatRepository,
            ReservationRepository reservationRepository,
            Clock clock,
            ReservationTransactionExecutor transactionExecutor,
            MemberEligibilityPolicy eligibility
    ) {
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.clock = clock;
        this.transactionExecutor = transactionExecutor;
        this.eligibility = eligibility;
    }

    public ReservationTransitionService(
            SeatRepository seatRepository,
            ReservationRepository reservationRepository,
            Clock clock
    ) {
        this(
                seatRepository,
                reservationRepository,
                clock,
                new SynchronizedReservationTransactionExecutor(seatRepository, reservationRepository),
                MemberEligibilityPolicy.unrestricted()
        );
    }

    public TransitionResult confirm(long reservationId, long actorUserId) {
        return transition(
                reservationId,
                actorUserId,
                ReservationStatus.CONFIRMED,
                SeatStatus.SOLD,
                ErrorCode.RESERVATION_NOT_CONFIRMABLE,
                true
        );
    }

    public TransitionResult cancel(long reservationId, long actorUserId) {
        return transition(
                reservationId,
                actorUserId,
                ReservationStatus.CANCELLED,
                SeatStatus.AVAILABLE,
                ErrorCode.RESERVATION_NOT_CANCELABLE,
                false
        );
    }

    private TransitionResult transition(
            long reservationId,
            long actorUserId,
            ReservationStatus targetReservationStatus,
            SeatStatus targetSeatStatus,
            ErrorCode invalidTransitionError,
            boolean rejectExpired
    ) {
        return transactionExecutor.execute(() -> {
            if (rejectExpired) {
                eligibility.requireActiveForWrite(actorUserId);
            } else {
                eligibility.requireReadable(actorUserId);
            }
            Reservation reservation = reservationRepository.findByIdForUpdate(reservationId)
                    .orElseThrow(() -> new ApiException(ErrorCode.RESERVATION_NOT_FOUND));
            if (reservation.userId() != actorUserId) {
                throw new ApiException(ErrorCode.RESERVATION_NOT_FOUND);
            }
            if (reservation.status() != ReservationStatus.PENDING) {
                throw new ApiException(invalidTransitionError);
            }
            Instant now = Instant.now(clock);
            if (rejectExpired && reservation.expiresAt().isBefore(now)) {
                throw new ApiException(invalidTransitionError);
            }
            Seat seat = seatRepository.findByIdForUpdate(reservation.seatId())
                    .orElseThrow(() -> new IllegalStateException("Reserved seat does not exist"));
            if (seat.status() != SeatStatus.HELD) {
                throw new ApiException(invalidTransitionError);
            }

            seatRepository.changeStatus(reservation.seatId(), SeatStatus.HELD, targetSeatStatus)
                    .orElseThrow(() -> new IllegalStateException("Seat changed during reservation transition"));
            Reservation updated = reservationRepository.changeStatus(
                    reservationId,
                    ReservationStatus.PENDING,
                    targetReservationStatus
            ).orElseThrow(() -> new IllegalStateException("Reservation changed during transition"));

            return new TransitionResult(updated, targetSeatStatus, now);
        });
    }

    public record TransitionResult(
            Reservation reservation,
            SeatStatus seatStatus,
            Instant transitionedAt
    ) {
    }
}
