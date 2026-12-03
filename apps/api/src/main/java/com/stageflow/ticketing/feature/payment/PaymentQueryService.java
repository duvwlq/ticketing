package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.member.MemberEligibilityPolicy;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import org.springframework.stereotype.Service;

@Service
public class PaymentQueryService {

    private final PaymentRepository payments;
    private final MemberEligibilityPolicy eligibility;

    public PaymentQueryService(
            PaymentRepository payments,
            MemberEligibilityPolicy eligibility
    ) {
        this.payments = payments;
        this.eligibility = eligibility;
    }

    public PaymentSnapshot findOwned(long orderId, long actorUserId) {
        eligibility.requireReadable(actorUserId);
        PaymentSnapshot snapshot = payments.findByOrderId(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        if (snapshot.order().userId() != actorUserId) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        return snapshot;
    }
}
