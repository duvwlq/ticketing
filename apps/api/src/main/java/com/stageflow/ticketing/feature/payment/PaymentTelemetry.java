package com.stageflow.ticketing.feature.payment;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

@Component
public class PaymentTelemetry {

    private static final Logger LOGGER = LoggerFactory.getLogger("stageflow.payment");

    private final MeterRegistry registry;
    private final AtomicInteger reconciliationBacklog = new AtomicInteger();

    public PaymentTelemetry(MeterRegistry registry) {
        this.registry = registry;
        Gauge.builder(
                        "stageflow.payment.reconciliation.backlog",
                        reconciliationBacklog,
                        AtomicInteger::get)
                .description("Last observed bounded payment reconciliation backlog")
                .register(registry);
    }

    public void provider(String operation, PaymentProvider.ProviderOutcome outcome) {
        counter("stageflow.payment.provider.operations", operation, outcome.name())
                .increment();
        log("payment.provider.completed", operation, outcome.name());
    }

    public void webhook(String outcome) {
        counter("stageflow.payment.webhooks", "webhook", outcome).increment();
        log("payment.webhook.completed", "webhook", outcome);
    }

    public void reconciliation(
            PaymentModels.ReconciliationKind kind,
            String outcome
    ) {
        counter(
                "stageflow.payment.reconciliation.items",
                kind.name(),
                outcome
        ).increment();
        log("payment.reconciliation.item", kind.name(), outcome);
    }

    public void reconciliationBacklog(int backlog) {
        reconciliationBacklog.set(Math.max(0, Math.min(100, backlog)));
    }

    private Counter counter(String name, String operation, String outcome) {
        return Counter.builder(name)
                .tags("operation", operation, "outcome", outcome)
                .register(registry);
    }

    private void log(String event, String operation, String outcome) {
        String correlationId = MDC.get("correlationId");
        String traceId = MDC.get("traceId");
        LOGGER.info(
                "{\"event\":\"{}\",\"correlationId\":\"{}\","
                        + "\"traceId\":\"{}\",\"operation\":\"{}\","
                        + "\"outcome\":\"{}\"}",
                event,
                correlationId == null ? "background" : correlationId,
                traceId == null ? "background" : traceId,
                operation,
                outcome
        );
    }
}
