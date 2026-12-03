package com.stageflow.ticketing.feature.member;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("memory")
public class InMemoryMemberSupportRepository
        implements VerificationChallengeRepository, MemberAuditRepository {

    private final Map<Long, VerificationChallenge> challenges = new HashMap<>();
    private final List<MemberAuditEvent> events = new ArrayList<>();

    @Override
    public synchronized Optional<VerificationChallenge> findByUserIdForUpdate(long userId) {
        return Optional.ofNullable(challenges.get(userId));
    }

    @Override
    public synchronized Optional<VerificationChallenge> findByDigestForUpdate(String digest) {
        return challenges.values().stream()
                .filter(challenge -> challenge.tokenDigest().equals(digest))
                .findFirst();
    }

    @Override
    public synchronized VerificationChallenge replace(
            long userId,
            String digest,
            long generation,
            Instant issuedAt,
            Instant expiresAt
    ) {
        VerificationChallenge challenge =
                new VerificationChallenge(userId, digest, generation, issuedAt, expiresAt, null);
        challenges.put(userId, challenge);
        return challenge;
    }

    @Override
    public synchronized void markConsumed(long userId, long generation, Instant consumedAt) {
        VerificationChallenge current = challenges.get(userId);
        if (current != null && current.generation() == generation && current.consumedAt() == null) {
            challenges.put(userId, new VerificationChallenge(
                    current.userId(), current.tokenDigest(), current.generation(),
                    current.issuedAt(), current.expiresAt(), consumedAt
            ));
        }
    }

    @Override
    public synchronized void append(MemberAuditEvent event) {
        events.add(event);
    }

    @Override
    public synchronized List<MemberAuditEvent> findByTargetUserId(long targetUserId) {
        return events.stream().filter(event -> event.targetUserId() == targetUserId).toList();
    }
}
