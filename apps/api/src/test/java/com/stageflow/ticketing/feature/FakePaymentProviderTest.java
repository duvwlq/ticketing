package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.ChargeScenario;
import com.stageflow.ticketing.feature.payment.FakePaymentProvider.RefundScenario;
import com.stageflow.ticketing.feature.payment.PaymentDigests;
import com.stageflow.ticketing.feature.payment.PaymentProvider;
import org.junit.jupiter.api.Test;

class FakePaymentProviderTest {

    @Test
    void responseLossIsRecoveredByLookupWithoutASecondCharge() {
        FakePaymentProvider provider = new FakePaymentProvider();
        provider.scriptNextCharge(ChargeScenario.RESPONSE_LOST_AFTER_APPROVAL);
        var command = new PaymentProvider.ChargeCommand(
                "request-1", "order-1", 150_000, "KRW");

        assertThat(provider.charge(command).outcome())
                .isEqualTo(PaymentProvider.ProviderOutcome.UNKNOWN);
        assertThat(provider.lookupCharge(command.providerRequestId()).outcome())
                .isEqualTo(PaymentProvider.ProviderOutcome.APPROVED);
        assertThat(provider.charge(command).providerPaymentId())
                .isEqualTo("pay_request-1");
        assertThat(provider.chargeCalls()).isOne();
    }

    @Test
    void delayedChargeAndLostRefundCanBeResolvedDeterministically() {
        FakePaymentProvider provider = new FakePaymentProvider();
        provider.scriptNextCharge(ChargeScenario.DELAYED_APPROVAL);
        var charge = new PaymentProvider.ChargeCommand(
                "request-2", "order-2", 120_000, "KRW");

        assertThat(provider.charge(charge).outcome())
                .isEqualTo(PaymentProvider.ProviderOutcome.UNKNOWN);
        provider.approvePendingCharge(charge.providerRequestId());
        assertThat(provider.lookupCharge(charge.providerRequestId()).providerPaymentId())
                .isEqualTo("pay_request-2");

        provider.scriptNextRefund(RefundScenario.RESPONSE_LOST_AFTER_REFUND);
        var refund = new PaymentProvider.RefundCommand(
                "refund-request-2", "pay_request-2", 120_000, "KRW");
        assertThat(provider.refund(refund).outcome())
                .isEqualTo(PaymentProvider.ProviderOutcome.UNKNOWN);
        assertThat(provider.lookupRefund(refund.providerRefundRequestId()).outcome())
                .isEqualTo(PaymentProvider.ProviderOutcome.APPROVED);
        assertThat(provider.refundCalls()).isOne();
    }

    @Test
    void validatesAndHashesIdempotencyKeysWithoutReturningRawValues() {
        String raw = "client-key-00000001";
        assertThat(PaymentDigests.idempotencyKeyHash(raw))
                .hasSize(64)
                .doesNotContain(raw);

        assertThatThrownBy(() -> PaymentDigests.idempotencyKeyHash("short"))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).errorCode())
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_INVALID);
    }
}
