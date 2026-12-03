package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationKind;
import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationWork;
import com.stageflow.ticketing.feature.payment.PaymentModels.RefundStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PaymentReconciliationService {

    private static final int MAX_BATCH = 100;

    private final PaymentRepository payments;
    private final PaymentTransactionExecutor transactions;
    private final PaymentInitiationService initiation;
    private final PaymentCancellationService cancellation;
    private final PaymentTelemetry telemetry;
    private final Clock clock;

    public PaymentReconciliationService(
            PaymentRepository payments,
            PaymentTransactionExecutor transactions,
            PaymentInitiationService initiation,
            PaymentCancellationService cancellation,
            PaymentTelemetry telemetry,
            Clock clock
    ) {
        this.payments = payments;
        this.transactions = transactions;
        this.initiation = initiation;
        this.cancellation = cancellation;
        this.telemetry = telemetry;
        this.clock = clock;
    }

    public List<ReconciliationItem> preview(int limit) {
        int bounded = boundedLimit(limit);
        List<ReconciliationItem> items = payments.listReconciliationWork(
                        Instant.now(clock), bounded)
                .stream()
                .map(ReconciliationItem::from)
                .toList();
        telemetry.reconciliationBacklog(items.size());
        return items;
    }

    public ReconciliationResult run(int limit) {
        return runAt(Instant.now(clock), limit);
    }

    public ReconciliationResult runAt(Instant now, int limit) {
        int bounded = boundedLimit(limit);
        String leaseToken = UUID.randomUUID().toString().replace("-", "");
        List<ReconciliationWork> work = transactions.execute(
                () -> payments.claimReconciliationWork(
                        leaseToken, now, now.plusSeconds(30), bounded));
        List<ReconciliationOutcome> outcomes = new ArrayList<>();
        for (ReconciliationWork item : work) {
            ReconciliationOutcome outcome = process(item);
            outcomes.add(outcome);
            telemetry.reconciliation(item.kind(), outcome.name());
        }
        telemetry.reconciliationBacklog((int) outcomes.stream().filter(
                outcome -> outcome == ReconciliationOutcome.PENDING
                        || outcome == ReconciliationOutcome.FAILED).count());
        return new ReconciliationResult(
                now,
                outcomes.size(),
                (int) outcomes.stream().filter(
                        outcome -> outcome == ReconciliationOutcome.RESOLVED).count(),
                (int) outcomes.stream().filter(
                        outcome -> outcome == ReconciliationOutcome.PENDING).count(),
                (int) outcomes.stream().filter(
                        outcome -> outcome == ReconciliationOutcome.MANUAL_REVIEW).count(),
                (int) outcomes.stream().filter(
                        outcome -> outcome == ReconciliationOutcome.FAILED).count()
        );
    }

    private ReconciliationOutcome process(ReconciliationWork work) {
        try {
            PaymentSnapshot result = switch (work.kind()) {
                case CHARGE -> initiation.reconcileCharge(work.orderId());
                case REFUND -> cancellation.reconcileRefund(work.orderId());
                case COMPENSATION -> cancellation.compensate(work.orderId());
            };
            if (resolved(result)) {
                return ReconciliationOutcome.RESOLVED;
            }
            if (work.attempts() >= 5) {
                transactions.execute(() -> payments.markManualReview(
                        work.orderId(), work.kind(), Instant.now(clock)));
                return ReconciliationOutcome.MANUAL_REVIEW;
            }
            return ReconciliationOutcome.PENDING;
        } catch (RuntimeException exception) {
            if (work.attempts() >= 5) {
                transactions.execute(() -> payments.markManualReview(
                        work.orderId(), work.kind(), Instant.now(clock)));
                return ReconciliationOutcome.MANUAL_REVIEW;
            }
            return ReconciliationOutcome.FAILED;
        }
    }

    private boolean resolved(PaymentSnapshot snapshot) {
        if (snapshot.order().status() == OrderStatus.PAID
                || snapshot.order().status() == OrderStatus.CANCELLED
                || snapshot.order().status() == OrderStatus.PAYMENT_FAILED) {
            return true;
        }
        return snapshot.refund() != null
                && snapshot.refund().status() == RefundStatus.SUCCEEDED;
    }

    private int boundedLimit(int limit) {
        if (limit < 1 || limit > MAX_BATCH) {
            throw new IllegalArgumentException("Reconciliation limit must be between 1 and 100");
        }
        return limit;
    }

    public record ReconciliationItem(
            long orderId,
            ReconciliationKind kind,
            int attempts,
            Instant nextAttemptAt
    ) {
        static ReconciliationItem from(ReconciliationWork work) {
            return new ReconciliationItem(
                    work.orderId(), work.kind(), work.attempts(), work.nextAttemptAt());
        }
    }

    public record ReconciliationResult(
            Instant processedAt,
            int claimed,
            int resolved,
            int pending,
            int manualReview,
            int failed
    ) {
    }

    private enum ReconciliationOutcome {
        RESOLVED,
        PENDING,
        MANUAL_REVIEW,
        FAILED
    }
}
