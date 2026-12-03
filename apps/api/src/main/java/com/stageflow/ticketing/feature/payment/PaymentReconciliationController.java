package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.security.TicketingPrincipal;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/admin/payments/reconciliation")
public class PaymentReconciliationController {

    private final PaymentReconciliationService reconciliation;
    private final PaymentManualReviewService manualReview;

    public PaymentReconciliationController(
            PaymentReconciliationService reconciliation,
            PaymentManualReviewService manualReview
    ) {
        this.reconciliation = reconciliation;
        this.manualReview = manualReview;
    }

    @GetMapping
    public List<PaymentReconciliationService.ReconciliationItem> preview(
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit
    ) {
        return reconciliation.preview(limit);
    }

    @PostMapping("/run")
    public PaymentReconciliationService.ReconciliationResult run(
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit
    ) {
        return reconciliation.run(limit);
    }

    @GetMapping("/manual-review")
    public List<ManualReviewResponse> manualReview(
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit
    ) {
        return manualReview.list(limit).stream()
                .map(ManualReviewResponse::from)
                .toList();
    }

    @PostMapping("/manual-review/{orderId}/requeue")
    public ManualReviewResponse requeue(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @PathVariable @Positive long orderId,
            @Valid @RequestBody RequeueRequest request
    ) {
        return ManualReviewResponse.from(manualReview.requeue(
                orderId,
                principal.getUsername(),
                request.reason()
        ));
    }

    public record RequeueRequest(
            @NotBlank @Size(min = 3, max = 500) String reason
    ) {
    }

    public record ManualReviewResponse(
            long orderId,
            PaymentModels.OrderStatus orderStatus,
            PaymentModels.AttemptStatus attemptStatus,
            int reconciliationAttempts,
            PaymentModels.PaymentStatus paymentStatus,
            PaymentModels.RefundStatus refundStatus,
            Instant updatedAt
    ) {
        static ManualReviewResponse from(PaymentSnapshot snapshot) {
            return new ManualReviewResponse(
                    snapshot.order().id(),
                    snapshot.order().status(),
                    snapshot.attempt().status(),
                    snapshot.refund() == null
                            ? snapshot.attempt().reconciliationAttempts()
                            : snapshot.refund().reconciliationAttempts(),
                    snapshot.payment() == null ? null : snapshot.payment().status(),
                    snapshot.refund() == null ? null : snapshot.refund().status(),
                    snapshot.order().updatedAt()
            );
        }
    }
}
