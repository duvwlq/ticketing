package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.feature.reservation.ReservationPaymentExpirationPolicy;
import org.springframework.stereotype.Component;

@Component
public class PaymentExpirationPolicy implements ReservationPaymentExpirationPolicy {

    private final PaymentRepository payments;

    public PaymentExpirationPolicy(PaymentRepository payments) {
        this.payments = payments;
    }

    @Override
    public boolean blocksExpiration(long reservationId) {
        return payments.blocksExpiration(reservationId);
    }
}
