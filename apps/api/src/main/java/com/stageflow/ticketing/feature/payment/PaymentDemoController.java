package com.stageflow.ticketing.feature.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@Profile("demo")
@RequestMapping("/api/demo/payments/faults")
public class PaymentDemoController {

    private final FakePaymentProvider provider;

    public PaymentDemoController(FakePaymentProvider provider) {
        this.provider = provider;
    }

    @PostMapping("/charge")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public FaultScriptResponse charge(@Valid @RequestBody ChargeFaultRequest request) {
        provider.scriptNextCharge(request.scenario());
        return new FaultScriptResponse("CHARGE", request.scenario().name(), Instant.now());
    }

    @PostMapping("/refund")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public FaultScriptResponse refund(@Valid @RequestBody RefundFaultRequest request) {
        provider.scriptNextRefund(request.scenario());
        return new FaultScriptResponse("REFUND", request.scenario().name(), Instant.now());
    }

    public record ChargeFaultRequest(
            @NotNull FakePaymentProvider.ChargeScenario scenario
    ) {
    }

    public record RefundFaultRequest(
            @NotNull FakePaymentProvider.RefundScenario scenario
    ) {
    }

    public record FaultScriptResponse(
            String operation,
            String scenario,
            Instant acceptedAt
    ) {
    }
}
