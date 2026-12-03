package com.stageflow.ticketing.feature.payment;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!production")
public class FakePaymentProvider implements PaymentProvider {

    private final Queue<ChargeScenario> chargeScripts = new ArrayDeque<>();
    private final Queue<RefundScenario> refundScripts = new ArrayDeque<>();
    private final Map<String, ChargeResult> charges = new HashMap<>();
    private final Map<String, RefundResult> refunds = new HashMap<>();
    private int chargeCalls;
    private int refundCalls;

    @Override
    public synchronized ChargeResult charge(ChargeCommand command) {
        ChargeResult existing = charges.get(command.providerRequestId());
        if (existing != null) {
            return existing;
        }
        chargeCalls++;
        ChargeScenario scenario = chargeScripts.isEmpty()
                ? ChargeScenario.APPROVE
                : chargeScripts.remove();
        String paymentId = "pay_" + command.providerRequestId();
        return switch (scenario) {
            case APPROVE -> storeCharge(command.providerRequestId(), ChargeResult.approved(paymentId));
            case DECLINE -> storeCharge(command.providerRequestId(), ChargeResult.declined("declined"));
            case TIMEOUT_BEFORE_EFFECT -> ChargeResult.unknown("timeout");
            case RESPONSE_LOST_AFTER_APPROVAL -> {
                charges.put(command.providerRequestId(), ChargeResult.approved(paymentId));
                yield ChargeResult.unknown("response_lost");
            }
            case DELAYED_APPROVAL -> storeCharge(
                    command.providerRequestId(), ChargeResult.unknown("processing"));
        };
    }

    @Override
    public synchronized ChargeResult lookupCharge(String providerRequestId) {
        return charges.getOrDefault(providerRequestId, ChargeResult.unknown("not_found"));
    }

    @Override
    public synchronized RefundResult refund(RefundCommand command) {
        RefundResult existing = refunds.get(command.providerRefundRequestId());
        if (existing != null) {
            return existing;
        }
        refundCalls++;
        RefundScenario scenario = refundScripts.isEmpty()
                ? RefundScenario.APPROVE
                : refundScripts.remove();
        String refundId = "refund_" + command.providerRefundRequestId();
        return switch (scenario) {
            case APPROVE -> storeRefund(
                    command.providerRefundRequestId(), RefundResult.approved(refundId));
            case DECLINE -> storeRefund(
                    command.providerRefundRequestId(), RefundResult.declined("declined"));
            case TIMEOUT_BEFORE_EFFECT -> RefundResult.unknown("timeout");
            case RESPONSE_LOST_AFTER_REFUND -> {
                refunds.put(command.providerRefundRequestId(), RefundResult.approved(refundId));
                yield RefundResult.unknown("response_lost");
            }
            case DELAYED_APPROVAL -> storeRefund(
                    command.providerRefundRequestId(), RefundResult.unknown("processing"));
        };
    }

    @Override
    public synchronized RefundResult lookupRefund(String providerRefundRequestId) {
        return refunds.getOrDefault(
                providerRefundRequestId, RefundResult.unknown("not_found"));
    }

    public synchronized void scriptNextCharge(ChargeScenario scenario) {
        chargeScripts.add(scenario);
    }

    public synchronized void scriptNextRefund(RefundScenario scenario) {
        refundScripts.add(scenario);
    }

    public synchronized void approvePendingCharge(String providerRequestId) {
        charges.put(providerRequestId, ChargeResult.approved("pay_" + providerRequestId));
    }

    public synchronized void approvePendingRefund(String providerRefundRequestId) {
        refunds.put(
                providerRefundRequestId,
                RefundResult.approved("refund_" + providerRefundRequestId));
    }

    public synchronized int chargeCalls() {
        return chargeCalls;
    }

    public synchronized int refundCalls() {
        return refundCalls;
    }

    public synchronized void reset() {
        chargeScripts.clear();
        refundScripts.clear();
        charges.clear();
        refunds.clear();
        chargeCalls = 0;
        refundCalls = 0;
    }

    private ChargeResult storeCharge(String requestId, ChargeResult result) {
        charges.put(requestId, result);
        return result;
    }

    private RefundResult storeRefund(String requestId, RefundResult result) {
        refunds.put(requestId, result);
        return result;
    }

    public enum ChargeScenario {
        APPROVE,
        DECLINE,
        TIMEOUT_BEFORE_EFFECT,
        RESPONSE_LOST_AFTER_APPROVAL,
        DELAYED_APPROVAL
    }

    public enum RefundScenario {
        APPROVE,
        DECLINE,
        TIMEOUT_BEFORE_EFFECT,
        RESPONSE_LOST_AFTER_REFUND,
        DELAYED_APPROVAL
    }
}
