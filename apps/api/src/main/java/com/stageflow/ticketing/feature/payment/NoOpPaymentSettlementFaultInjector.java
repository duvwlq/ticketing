package com.stageflow.ticketing.feature.payment;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("production")
public class NoOpPaymentSettlementFaultInjector
        implements PaymentSettlementFaultInjector {

    @Override
    public void afterChargeBeforeLocalApply(PaymentProvider.ChargeResult result) {
    }

    @Override
    public void afterRefundBeforeLocalApply(PaymentProvider.RefundResult result) {
    }
}
