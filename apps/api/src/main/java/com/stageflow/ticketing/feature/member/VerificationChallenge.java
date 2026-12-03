package com.stageflow.ticketing.feature.member;

import java.time.Instant;

public record VerificationChallenge(
        long userId,
        String tokenDigest,
        long generation,
        Instant issuedAt,
        Instant expiresAt,
        Instant consumedAt
) {

    public boolean expiredAt(Instant now) {
        return expiresAt.isBefore(now);
    }

    public boolean consumed() {
        return consumedAt != null;
    }
}
