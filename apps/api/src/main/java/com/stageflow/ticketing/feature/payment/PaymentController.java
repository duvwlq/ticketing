package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.security.TicketingPrincipal;
import com.stageflow.ticketing.feature.payment.PaymentModels.AttemptStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentInitiationService initiation;
    private final PaymentQueryService queries;
    private final PaymentCancellationService cancellations;

    public PaymentController(
            PaymentInitiationService initiation,
            PaymentQueryService queries,
            PaymentCancellationService cancellations
    ) {
        this.initiation = initiation;
        this.queries = queries;
        this.cancellations = cancellations;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> initiate(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody InitiatePaymentRequest request
    ) {
        PaymentInitiationService.InitiationResult result = initiation.initiate(
                idempotencyKey,
                request.reservationId(),
                principal.userId()
        );
        return ResponseEntity.status(
                        result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(PaymentResponse.from(result.snapshot()));
    }

    @GetMapping("/{orderId}")
    public PaymentResponse findById(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @PathVariable @Positive long orderId
    ) {
        return PaymentResponse.from(queries.findOwned(orderId, principal.userId()));
    }

    @PostMapping("/{orderId}/retry")
    public ResponseEntity<PaymentResponse> retry(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @PathVariable @Positive long orderId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        PaymentInitiationService.InitiationResult result = initiation.retry(
                idempotencyKey,
                orderId,
                principal.userId()
        );
        return ResponseEntity.ok(PaymentResponse.from(result.snapshot()));
    }

    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<PaymentResponse> cancel(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @PathVariable @Positive long orderId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        PaymentCancellationService.CancellationResult result = cancellations.cancel(
                idempotencyKey,
                orderId,
                principal.userId()
        );
        return ResponseEntity.ok(PaymentResponse.from(result.snapshot()));
    }

    public record InitiatePaymentRequest(@Positive long reservationId) {
    }

    public record PaymentResponse(
            long orderId,
            long reservationId,
            long amount,
            String currency,
            OrderStatus status,
            AttemptStatus attemptStatus,
            PaymentStatus paymentStatus,
            long refundedAmount,
            Instant createdAt,
            Instant updatedAt
    ) {
        static PaymentResponse from(PaymentSnapshot snapshot) {
            return new PaymentResponse(
                    snapshot.order().id(),
                    snapshot.order().reservationId(),
                    snapshot.order().amount(),
                    snapshot.order().currency(),
                    snapshot.order().status(),
                    snapshot.attempt().status(),
                    snapshot.payment() == null ? null : snapshot.payment().status(),
                    snapshot.payment() == null ? 0 : snapshot.payment().refundedAmount(),
                    snapshot.order().createdAt(),
                    snapshot.order().updatedAt()
            );
        }
    }
}
