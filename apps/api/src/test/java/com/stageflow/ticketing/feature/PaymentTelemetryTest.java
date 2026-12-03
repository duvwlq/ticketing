package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationKind;
import com.stageflow.ticketing.feature.payment.PaymentProvider.ProviderOutcome;
import com.stageflow.ticketing.feature.payment.PaymentTelemetry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class PaymentTelemetryTest {

    @Test
    void exposesOnlyBoundedPaymentProviderWebhookAndRecoveryLabels() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        PaymentTelemetry telemetry = new PaymentTelemetry(registry);

        telemetry.provider("CHARGE", ProviderOutcome.UNKNOWN);
        telemetry.webhook("REJECTED");
        telemetry.reconciliation(ReconciliationKind.REFUND, "MANUAL_REVIEW");
        telemetry.reconciliationBacklog(160);

        assertThat(registry.get("stageflow.payment.provider.operations")
                .tags("operation", "CHARGE", "outcome", "UNKNOWN")
                .counter().count()).isOne();
        assertThat(registry.get("stageflow.payment.webhooks")
                .tags("operation", "webhook", "outcome", "REJECTED")
                .counter().count()).isOne();
        assertThat(registry.get("stageflow.payment.reconciliation.items")
                .tags("operation", "REFUND", "outcome", "MANUAL_REVIEW")
                .counter().count()).isOne();
        assertThat(registry.get("stageflow.payment.reconciliation.backlog")
                .gauge().value()).isEqualTo(100);
        assertThat(registry.getMeters()).allSatisfy(meter ->
                assertThat(meter.getId().getTags())
                        .noneMatch(tag -> tag.getKey().contains("id")
                                || tag.getKey().contains("key")
                                || tag.getKey().contains("member")));
    }

    @Test
    void emitsCorrelatedStructuredLogWithoutLedgerOrSecretIdentifiers(
            CapturedOutput output
    ) {
        PaymentTelemetry telemetry = new PaymentTelemetry(new SimpleMeterRegistry());
        MDC.put("correlationId", "corr-payment-test");
        MDC.put("traceId", "0123456789abcdef0123456789abcdef");
        try {
            telemetry.provider("REFUND_LOOKUP", ProviderOutcome.APPROVED);
        } finally {
            MDC.clear();
        }

        assertThat(output.getOut())
                .contains("\"event\":\"payment.provider.completed\"")
                .contains("\"correlationId\":\"corr-payment-test\"")
                .contains("\"traceId\":\"0123456789abcdef0123456789abcdef\"")
                .contains("\"operation\":\"REFUND_LOOKUP\"")
                .contains("\"outcome\":\"APPROVED\"")
                .doesNotContain(
                        "idempotencyKey",
                        "orderId",
                        "memberId",
                        "providerPaymentId",
                        "providerRefundId",
                        "webhookSecret"
                );
    }
}
