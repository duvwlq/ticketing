package com.stageflow.ticketing.feature.payment;

public interface PaymentSettlementFaultInjector {

    void afterChargeBeforeLocalApply(PaymentProvider.ChargeResult result);

    void afterRefundBeforeLocalApply(PaymentProvider.RefundResult result);
}
