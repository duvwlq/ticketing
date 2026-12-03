package com.stageflow.ticketing.feature.reservation;

import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("memory")
public class SynchronizedReservationTransactionExecutor implements ReservationTransactionExecutor {

    private final QueueEntryRepository queueEntryRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;

    @Autowired
    public SynchronizedReservationTransactionExecutor(
            QueueEntryRepository queueEntryRepository,
            SeatRepository seatRepository,
            ReservationRepository reservationRepository
    ) {
        this.queueEntryRepository = queueEntryRepository;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
    }

    public SynchronizedReservationTransactionExecutor(
            SeatRepository seatRepository,
            ReservationRepository reservationRepository
    ) {
        this.queueEntryRepository = null;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
    }

    @Override
    public <T> T execute(Supplier<T> operation) {
        if (queueEntryRepository == null) {
            synchronized (seatRepository) {
                synchronized (reservationRepository) {
                    return operation.get();
                }
            }
        }
        synchronized (queueEntryRepository) {
            synchronized (seatRepository) {
                synchronized (reservationRepository) {
                    return operation.get();
                }
            }
        }
    }
}
