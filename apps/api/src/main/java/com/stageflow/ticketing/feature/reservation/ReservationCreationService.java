package com.stageflow.ticketing.feature.reservation;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.event.EventRepository;
import com.stageflow.ticketing.feature.event.EventSchedule;
import com.stageflow.ticketing.feature.member.MemberEligibilityPolicy;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.seat.Seat;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import com.stageflow.ticketing.feature.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ReservationCreationService {

    private static final Duration DEFAULT_HOLD_DURATION = Duration.ofMinutes(10);

    private final QueueEntryRepository queueEntryRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final Duration holdDuration;
    private final ReservationTransactionExecutor transactionExecutor;
    private final MemberEligibilityPolicy eligibility;

    @Autowired
    public ReservationCreationService(
            QueueEntryRepository queueEntryRepository,
            SeatRepository seatRepository,
            ReservationRepository reservationRepository,
            EventRepository eventRepository,
            UserRepository userRepository,
            Clock clock,
            @Value("${ticketing.reservation-hold-duration:PT10M}") Duration holdDuration,
            ReservationTransactionExecutor transactionExecutor,
            MemberEligibilityPolicy eligibility
    ) {
        this.queueEntryRepository = queueEntryRepository;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.clock = clock;
        if (holdDuration.isZero() || holdDuration.isNegative()) {
            throw new IllegalArgumentException("Reservation hold duration must be positive");
        }
        this.holdDuration = holdDuration;
        this.transactionExecutor = transactionExecutor;
        this.eligibility = eligibility;
    }

    public ReservationCreationService(
            QueueEntryRepository queueEntryRepository,
            SeatRepository seatRepository,
            ReservationRepository reservationRepository,
            EventRepository eventRepository,
            UserRepository userRepository,
            Clock clock
    ) {
        this(
                queueEntryRepository,
                seatRepository,
                reservationRepository,
                eventRepository,
                userRepository,
                clock,
                DEFAULT_HOLD_DURATION,
                new SynchronizedReservationTransactionExecutor(
                        queueEntryRepository, seatRepository, reservationRepository),
                MemberEligibilityPolicy.unrestricted()
        );
    }

    public Reservation create(String token, long userId, long seatId) {
        if (token == null || token.isBlank()) {
            throw new ApiException(ErrorCode.QUEUE_TOKEN_MISSING);
        }

        return transactionExecutor.execute(() -> createAtomically(token, userId, seatId));
    }

    private Reservation createAtomically(String token, long userId, long seatId) {
        eligibility.requireActiveForWrite(userId);
        Instant now = Instant.now(clock);
        QueueEntry queueEntry = requireReservableQueueEntry(token, userId, now);

        if (!userRepository.existsById(userId)) {
            throw new ApiException(ErrorCode.USER_NOT_FOUND);
        }

        Seat seat = seatRepository.findByIdForUpdate(seatId)
                .orElseThrow(() -> new ApiException(ErrorCode.SEAT_NOT_FOUND));
        EventSchedule schedule = eventRepository.findScheduleById(seat.scheduleId())
                .orElseThrow(() -> new ApiException(ErrorCode.SEAT_NOT_FOUND));
        if (queueEntry.eventId() != schedule.eventId()) {
            throw new ApiException(ErrorCode.QUEUE_EVENT_MISMATCH);
        }
        if (reservationRepository.existsPendingByUserId(userId)) {
            throw new ApiException(ErrorCode.USER_PENDING_RESERVATION_LIMIT_EXCEEDED);
        }
        if (seat.status() != SeatStatus.AVAILABLE) {
            throw new ApiException(ErrorCode.SEAT_NOT_RESERVABLE);
        }

        seatRepository.changeStatus(seatId, SeatStatus.AVAILABLE, SeatStatus.HELD)
                .orElseThrow(() -> new ApiException(ErrorCode.SEAT_NOT_RESERVABLE));
        Reservation reservation = reservationRepository.saveNew(new Reservation(
                0L,
                userId,
                seatId,
                ReservationStatus.PENDING,
                now,
                now.plus(holdDuration)
        ));
        queueEntryRepository.changeStatus(token, QueueEntryStatus.ALLOWED, QueueEntryStatus.CONSUMED)
                .orElseThrow(ReservationQueueStateConflictException::new);
        return reservation;
    }

    private QueueEntry requireReservableQueueEntry(String token, long actorUserId, Instant now) {
        QueueEntry entry = queueEntryRepository.findByTokenForUpdate(token)
                .orElseThrow(() -> new ApiException(ErrorCode.QUEUE_TOKEN_INVALID));
        if (entry.userId() != actorUserId) {
            throw new ApiException(ErrorCode.QUEUE_TOKEN_SUBJECT_MISMATCH);
        }
        if (entry.isExpiredAt(now)) {
            queueEntryRepository.changeStatus(token, entry.status(), QueueEntryStatus.EXPIRED);
            throw new ApiException(ErrorCode.QUEUE_TOKEN_INVALID);
        }
        if (entry.status() == QueueEntryStatus.WAITING) {
            throw new ApiException(ErrorCode.QUEUE_ENTRY_NOT_ALLOWED);
        }
        if (entry.status() != QueueEntryStatus.ALLOWED) {
            throw new ApiException(ErrorCode.QUEUE_TOKEN_INVALID);
        }
        return entry;
    }
}
