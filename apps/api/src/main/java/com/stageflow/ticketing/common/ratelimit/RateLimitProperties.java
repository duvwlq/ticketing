package com.stageflow.ticketing.common.ratelimit;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties("ticketing.rate-limit")
@Validated
public class RateLimitProperties {

    private boolean enabled;
    @NotNull
    private Duration storeTimeout = Duration.ofMillis(250);
    @Valid
    private Map<RateLimitPolicy, Quota> policies = defaultPolicies();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Duration getStoreTimeout() {
        return storeTimeout;
    }

    public void setStoreTimeout(Duration storeTimeout) {
        this.storeTimeout = storeTimeout;
    }

    @AssertTrue(message = "store-timeout must be positive")
    public boolean isStoreTimeoutPositive() {
        return storeTimeout != null && !storeTimeout.isZero() && !storeTimeout.isNegative();
    }

    public Map<RateLimitPolicy, Quota> getPolicies() {
        return policies;
    }

    public void setPolicies(Map<RateLimitPolicy, Quota> policies) {
        this.policies = policies;
    }

    public RateLimitRule rule(RateLimitPolicy policy, int cost) {
        Quota quota = policies.get(policy);
        if (quota == null) {
            throw new IllegalStateException("Missing rate limit policy: " + policy);
        }
        return new RateLimitRule(
                policy,
                quota.getBurstLimit(),
                Duration.ofSeconds(1),
                quota.getSustainedLimit(),
                Duration.ofMinutes(1),
                cost
        );
    }

    private Map<RateLimitPolicy, Quota> defaultPolicies() {
        Map<RateLimitPolicy, Quota> defaults = new EnumMap<>(RateLimitPolicy.class);
        for (RateLimitPolicy policy : RateLimitPolicy.values()) {
            defaults.put(policy, new Quota(policy.burstLimit(), policy.sustainedLimit()));
        }
        return defaults;
    }

    public static class Quota {
        @Positive
        private int burstLimit;
        @Positive
        private int sustainedLimit;

        public Quota() {
        }

        public Quota(int burstLimit, int sustainedLimit) {
            this.burstLimit = burstLimit;
            this.sustainedLimit = sustainedLimit;
        }

        public int getBurstLimit() {
            return burstLimit;
        }

        public void setBurstLimit(int burstLimit) {
            this.burstLimit = burstLimit;
        }

        public int getSustainedLimit() {
            return sustainedLimit;
        }

        public void setSustainedLimit(int sustainedLimit) {
            this.sustainedLimit = sustainedLimit;
        }
    }
}
