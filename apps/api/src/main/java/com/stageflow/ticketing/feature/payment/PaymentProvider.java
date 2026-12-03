package com.stageflow.ticketing.feature.payment;

public interface PaymentProvider {

    ChargeResult charge(ChargeCommand command);

    ChargeResult lookupCharge(String providerRequestId);

    RefundResult refund(RefundCommand command);

    RefundResult lookupRefund(String providerRefundRequestId);

    record ChargeCommand(
            String providerRequestId,
            String merchantOrderReference,
            long amount,
            String currency
    ) {
    }

    record ChargeResult(
            ProviderOutcome outcome,
            String providerPaymentId,
            String reason
    ) {
        public static ChargeResult approved(String providerPaymentId) {
            return new ChargeResult(ProviderOutcome.APPROVED, providerPaymentId, "approved");
        }

        public static ChargeResult declined(String reason) {
            return new ChargeResult(ProviderOutcome.DECLINED, null, reason);
        }

        public static ChargeResult unknown(String reason) {
            return new ChargeResult(ProviderOutcome.UNKNOWN, null, reason);
        }
    }

    record RefundCommand(
            String providerRefundRequestId,
            String providerPaymentId,
            long amount,
            String currency
    ) {
    }

    record RefundResult(
            ProviderOutcome outcome,
            String providerRefundId,
            String reason
    ) {
        public static RefundResult approved(String providerRefundId) {
            return new RefundResult(ProviderOutcome.APPROVED, providerRefundId, "approved");
        }

        public static RefundResult declined(String reason) {
            return new RefundResult(ProviderOutcome.DECLINED, null, reason);
        }

        public static RefundResult unknown(String reason) {
            return new RefundResult(ProviderOutcome.UNKNOWN, null, reason);
        }
    }

    enum ProviderOutcome {
        APPROVED,
        DECLINED,
        UNKNOWN
    }
}
