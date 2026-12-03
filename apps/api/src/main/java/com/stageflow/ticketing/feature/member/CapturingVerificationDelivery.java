package com.stageflow.ticketing.feature.member;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!production")
public class CapturingVerificationDelivery implements VerificationDeliveryPort {

    private final Map<Long, Delivery> deliveries = new ConcurrentHashMap<>();

    @Override
    public void deliver(long userId, String email, String rawToken) {
        deliveries.put(userId, new Delivery(email, rawToken));
    }

    public Optional<Delivery> latestFor(long userId) {
        return Optional.ofNullable(deliveries.get(userId));
    }

    public record Delivery(String email, String rawToken) {
    }
}
