package com.stageflow.ticketing.feature.payment;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payment-webhooks")
public class PaymentWebhookController {

    private final PaymentWebhookService webhooks;

    public PaymentWebhookController(PaymentWebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PostMapping(
            value = "/provider-neutral",
            consumes = "application/json",
            produces = "application/json"
    )
    public ResponseEntity<PaymentWebhookService.WebhookResult> receive(
            @RequestHeader("X-StageFlow-Event-Id") String eventId,
            @RequestHeader("X-StageFlow-Timestamp") String timestamp,
            @RequestHeader("X-StageFlow-Signature") String signature,
            @RequestBody byte[] rawBody
    ) {
        return ResponseEntity.ok(webhooks.handle(
                eventId, timestamp, signature, rawBody));
    }
}
