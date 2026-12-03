package com.stageflow.ticketing.feature.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "ticketing.payment")
public class PaymentProviderProperties {

    private String providerCredential = "";
    private String webhookSecret = "";
    private String previousWebhookSecret = "";

    public String getProviderCredential() {
        return providerCredential;
    }

    public void setProviderCredential(String providerCredential) {
        this.providerCredential = providerCredential;
    }

    public String getWebhookSecret() {
        return webhookSecret;
    }

    public void setWebhookSecret(String webhookSecret) {
        this.webhookSecret = webhookSecret;
    }

    public String getPreviousWebhookSecret() {
        return previousWebhookSecret;
    }

    public void setPreviousWebhookSecret(String previousWebhookSecret) {
        this.previousWebhookSecret = previousWebhookSecret;
    }
}
