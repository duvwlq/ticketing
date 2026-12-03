package com.stageflow.ticketing.feature.payment;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!production")
public class DeterministicPaymentSettlementFaultInjector
        implements PaymentSettlementFaultInjector {

    private boolean failAfterChargeApproval;
    private boolean failAfterRefundApproval;

    @Override
    public synchronized void afterChargeBeforeLocalApply(
            PaymentProvider.ChargeResult result
    ) {
        if (failAfterChargeApproval
                && result.outcome() == PaymentProvider.ProviderOutcome.APPROVED) {
            failAfterChargeApproval = false;
            throw new SimulatedPaymentProcessCrash(
                    "simulated crash after provider charge approval");
        }
    }

    @Override
    public synchronized void afterRefundBeforeLocalApply(
            PaymentProvider.RefundResult result
    ) {
        if (failAfterRefundApproval
                && result.outcome() == PaymentProvider.ProviderOutcome.APPROVED) {
            failAfterRefundApproval = false;
            throw new SimulatedPaymentProcessCrash(
                    "simulated crash after provider refund approval");
        }
    }

    public synchronized void failAfterNextChargeApproval() {
        failAfterChargeApproval = true;
    }

    public synchronized void failAfterNextRefundApproval() {
        failAfterRefundApproval = true;
    }

    public synchronized void reset() {
        failAfterChargeApproval = false;
        failAfterRefundApproval = false;
    }

    public static class SimulatedPaymentProcessCrash extends RuntimeException {

        public SimulatedPaymentProcessCrash(String message) {
            super(message);
        }
    }
}
