package com.stageflow.ticketing.feature.member;

public interface VerificationDeliveryPort {

    void deliver(long userId, String email, String rawToken);
}
