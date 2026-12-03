package com.stageflow.ticketing.feature.member;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("production")
public class UnavailableVerificationDelivery implements VerificationDeliveryPort {

    @Override
    public void deliver(long userId, String email, String rawToken) {
        throw new IllegalStateException("Production verification delivery provider is not configured");
    }
}
