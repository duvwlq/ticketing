package com.stageflow.ticketing.feature.queue;

public enum QueueEntryStatus {
    WAITING,
    ALLOWED,
    EXPIRED,
    CONSUMED;

    public boolean isActive() {
        return this == WAITING || this == ALLOWED;
    }
}
