package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import java.util.function.Supplier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("memory")
public class SynchronizedPaymentTransactionExecutor implements PaymentTransactionExecutor {

    private final SeatRepository seats;
    private final ReservationRepository reservations;
    private final PaymentRepository payments;

    public SynchronizedPaymentTransactionExecutor(
            SeatRepository seats,
            ReservationRepository reservations,
            PaymentRepository payments
    ) {
        this.seats = seats;
        this.reservations = reservations;
        this.payments = payments;
    }

    @Override
    public <T> T execute(Supplier<T> operation) {
        synchronized (seats) {
            synchronized (reservations) {
                synchronized (payments) {
                    return operation.get();
                }
            }
        }
    }
}
