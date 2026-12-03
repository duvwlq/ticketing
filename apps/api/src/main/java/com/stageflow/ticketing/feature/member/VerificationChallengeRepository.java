package com.stageflow.ticketing.feature.member;

import java.time.Instant;
import java.util.Optional;

public interface VerificationChallengeRepository {

    Optional<VerificationChallenge> findByUserIdForUpdate(long userId);

    Optional<VerificationChallenge> findByDigestForUpdate(String digest);

    VerificationChallenge replace(
            long userId,
            String digest,
            long generation,
            Instant issuedAt,
            Instant expiresAt
    );

    void markConsumed(long userId, long generation, Instant consumedAt);
}
