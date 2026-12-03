package com.stageflow.ticketing.common.ratelimit;

public enum RateLimitPolicy {
    PUBLIC_READ(FailureMode.FAIL_OPEN, 20, 120),
    PUBLIC_TOKEN(FailureMode.FAIL_CLOSED, 3, 10),
    USER_READ(FailureMode.FAIL_OPEN, 10, 120),
    USER_WRITE(FailureMode.FAIL_CLOSED, 3, 20),
    OPERATOR(FailureMode.FAIL_CLOSED, 2, 30);

    private final FailureMode failureMode;
    private final int burstLimit;
    private final int sustainedLimit;

    RateLimitPolicy(FailureMode failureMode, int burstLimit, int sustainedLimit) {
        this.failureMode = failureMode;
        this.burstLimit = burstLimit;
        this.sustainedLimit = sustainedLimit;
    }

    public FailureMode failureMode() {
        return failureMode;
    }

    public int burstLimit() {
        return burstLimit;
    }

    public int sustainedLimit() {
        return sustainedLimit;
    }

    public enum FailureMode {
        FAIL_OPEN,
        FAIL_CLOSED
    }
}
