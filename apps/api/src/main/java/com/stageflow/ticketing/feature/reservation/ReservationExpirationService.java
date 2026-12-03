package com.stageflow.ticketing.feature.reservation;

import com.stageflow.ticketing.feature.seat.Seat;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import com.stageflow.ticketing.common.observability.DomainTelemetry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ReservationExpirationService {

    private static final int EXPIRATION_BATCH_SIZE = 100;

    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final Clock clock;
    private final ReservationTransactionExecutor transactionExecutor;
    private final DomainTelemetry telemetry;
    private final ReservationPaymentExpirationPolicy paymentPolicy;

    @Autowired
    public ReservationExpirationService(
            SeatRepository seatRepository,
            ReservationRepository reservationRepository,
            Clock clock,
            ReservationTransactionExecutor transactionExecutor,
            DomainTelemetry telemetry,
            ReservationPaymentExpirationPolicy paymentPolicy
    ) {
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.clock = clock;
        this.transactionExecutor = transactionExecutor;
        this.telemetry = telemetry;
        this.paymentPolicy = paymentPolicy;
    }

    public ReservationExpirationService(
            SeatRepository seatRepository,
            ReservationRepository reservationRepository,
            Clock clock
    ) {
        this(
                seatRepository,
                reservationRepository,
                clock,
                new SynchronizedReservationTransactionExecutor(seatRepository, reservationRepository),
                DomainTelemetry.noop(),
                ReservationPaymentExpirationPolicy.none()
        );
    }

    public ExpirationResult expirePendingReservations() {
        Instant now = Instant.now(clock);

        try {
            ExpirationBatch batch = transactionExecutor.execute(() -> {
                List<Reservation> targets = reservationRepository.findPendingExpiringBeforeForUpdate(
                                now, EXPIRATION_BATCH_SIZE)
                        .stream()
                        .filter(reservation -> !paymentPolicy.blocksExpiration(reservation.id()))
                        .toList();
                validateHeldSeats(targets);

                List<Long> expiredReservationIds = targets.stream()
                        .map(this::expire)
                        .toList();
                List<Duration> lags = targets.stream()
                        .map(reservation -> Duration.between(reservation.expiresAt(), now))
                        .toList();
                return new ExpirationBatch(new ExpirationResult(now, expiredReservationIds), lags);
            });
            telemetry.expirationSucceeded(batch.result().expiredCount(), batch.lags());
            return batch.result();
        } catch (RuntimeException exception) {
            telemetry.expirationFailed();
            throw exception;
        }
    }

    private void validateHeldSeats(List<Reservation> targets) {
        for (Reservation reservation : targets) {
            Seat seat = seatRepository.findByIdForUpdate(reservation.seatId())
                    .orElseThrow(() -> new IllegalStateException("Reserved seat does not exist"));
            if (seat.status() != SeatStatus.HELD) {
                throw new IllegalStateException("Pending reservation must hold its seat");
            }
        }
    }

    private long expire(Reservation reservation) {
        seatRepository.changeStatus(reservation.seatId(), SeatStatus.HELD, SeatStatus.AVAILABLE)
                .orElseThrow(() -> new IllegalStateException("Seat changed during expiration"));
        reservationRepository.changeStatus(
                reservation.id(),
                ReservationStatus.PENDING,
                ReservationStatus.EXPIRED
        ).orElseThrow(() -> new IllegalStateException("Reservation changed during expiration"));
        return reservation.id();
    }

    public record ExpirationResult(
            Instant processedAt,
            List<Long> expiredReservationIds
    ) {
        public int expiredCount() {
            return expiredReservationIds.size();
        }
    }

    private record ExpirationBatch(ExpirationResult result, List<Duration> lags) {
    }
}
