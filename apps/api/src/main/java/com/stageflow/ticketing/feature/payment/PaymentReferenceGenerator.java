package com.stageflow.ticketing.feature.payment;

import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class PaymentReferenceGenerator {

    public String chargeRequest() {
        return "charge_" + random();
    }

    public String merchantOrder() {
        return "order_" + random();
    }

    public String refundRequest() {
        return "refund_" + random();
    }

    private String random() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
