package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class PaymentManualReviewService {

    private final PaymentRepository payments;
    private final PaymentTransactionExecutor transactions;
    private final Clock clock;

    public PaymentManualReviewService(
            PaymentRepository payments,
            PaymentTransactionExecutor transactions,
            Clock clock
    ) {
        this.payments = payments;
        this.transactions = transactions;
        this.clock = clock;
    }

    public List<PaymentSnapshot> list(int limit) {
        return transactions.execute(() -> payments.listManualReview(limit));
    }

    public PaymentSnapshot requeue(
            long orderId,
            String actor,
            String reason
    ) {
        String normalizedReason = reason == null ? "" : reason.trim();
        if (normalizedReason.length() < 3 || normalizedReason.length() > 500) {
            throw new ApiException(ErrorCode.INVALID_REQUEST);
        }
        return transactions.execute(() -> payments.requeueManualReview(
                orderId,
                actor,
                normalizedReason,
                Instant.now(clock)
        ));
    }
}
