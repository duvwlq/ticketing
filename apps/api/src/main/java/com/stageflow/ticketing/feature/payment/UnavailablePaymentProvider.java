package com.stageflow.ticketing.feature.payment;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("production")
public class UnavailablePaymentProvider implements PaymentProvider {

    @Override
    public ChargeResult charge(ChargeCommand command) {
        return ChargeResult.unknown("provider_adapter_not_configured");
    }

    @Override
    public ChargeResult lookupCharge(String providerRequestId) {
        return ChargeResult.unknown("provider_adapter_not_configured");
    }

    @Override
    public RefundResult refund(RefundCommand command) {
        return RefundResult.unknown("provider_adapter_not_configured");
    }

    @Override
    public RefundResult lookupRefund(String providerRefundRequestId) {
        return RefundResult.unknown("provider_adapter_not_configured");
    }
}
