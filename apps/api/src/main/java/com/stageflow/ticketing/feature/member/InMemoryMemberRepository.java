package com.stageflow.ticketing.feature.member;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("memory")
public class InMemoryMemberRepository implements MemberRepository {

    private final AtomicLong ids = new AtomicLong(1000);
    private final Map<Long, Member> members = new HashMap<>();
    private final Map<String, EmailClaim> emailClaims = new HashMap<>();

    public InMemoryMemberRepository() {
        seed(11, "User Eleven", "user11@stageflow.test");
        seed(12, "User Twelve", "user12@stageflow.test");
        seed(13, "User Thirteen", "user13@stageflow.test");
    }

    @Override
    public synchronized Member create(
            String name,
            String email,
            String pendingEmail,
            MemberStatus status
    ) {
        long id = ids.incrementAndGet();
        Member member = new Member(id, name, email, pendingEmail, status, 0, null, null, null);
        members.put(id, member);
        return member;
    }

    @Override
    public synchronized boolean existsById(long userId) {
        return members.containsKey(userId);
    }

    @Override
    public synchronized void deleteUnprovisioned(long userId) {
        releaseEmail(userId, EmailClaimType.CURRENT);
        releaseEmail(userId, EmailClaimType.PENDING);
        members.remove(userId);
    }

    @Override
    public synchronized Optional<Member> findById(long userId) {
        return Optional.ofNullable(members.get(userId));
    }

    @Override
    public synchronized Optional<Member> findByIdForUpdate(long userId) {
        return findById(userId);
    }

    @Override
    public synchronized Optional<Member> changeStatus(
            long userId,
            long expectedVersion,
            MemberStatus expectedStatus,
            MemberStatus targetStatus,
            Instant transitionedAt
    ) {
        Member current = members.get(userId);
        if (current == null || current.version() != expectedVersion || current.status() != expectedStatus) {
            return Optional.empty();
        }
        Member changed = new Member(
                current.id(), current.name(), current.email(), current.pendingEmail(), targetStatus,
                current.version() + 1, current.verifiedAt(),
                targetStatus == MemberStatus.SUSPENDED ? transitionedAt : null,
                current.withdrawnAt()
        );
        members.put(userId, changed);
        return Optional.of(changed);
    }

    @Override
    public synchronized Optional<Member> updateProfile(
            long userId,
            long expectedVersion,
            String name,
            String email,
            String pendingEmail,
            MemberStatus status,
            Instant verifiedAt
    ) {
        Member current = members.get(userId);
        if (current == null || current.version() != expectedVersion) {
            return Optional.empty();
        }
        Member changed = new Member(
                current.id(), name, email, pendingEmail, status, current.version() + 1,
                verifiedAt, current.suspendedAt(), current.withdrawnAt()
        );
        members.put(userId, changed);
        return Optional.of(changed);
    }

    @Override
    public synchronized Optional<Member> withdraw(long userId, long expectedVersion, Instant withdrawnAt) {
        Member current = members.get(userId);
        if (current == null || current.version() != expectedVersion) {
            return Optional.empty();
        }
        releaseEmail(userId, EmailClaimType.CURRENT);
        releaseEmail(userId, EmailClaimType.PENDING);
        Member changed = new Member(
                current.id(), null, null, null, MemberStatus.WITHDRAWN, current.version() + 1,
                current.verifiedAt(), current.suspendedAt(), withdrawnAt
        );
        members.put(userId, changed);
        return Optional.of(changed);
    }

    @Override
    public synchronized boolean claimEmail(long userId, String canonicalEmail, EmailClaimType claimType) {
        EmailClaim existing = emailClaims.get(canonicalEmail);
        if (existing != null && existing.userId() != userId) {
            return false;
        }
        releaseEmail(userId, claimType);
        emailClaims.put(canonicalEmail, new EmailClaim(userId, claimType));
        return true;
    }

    @Override
    public synchronized void releaseEmail(long userId, EmailClaimType claimType) {
        emailClaims.entrySet().removeIf(entry ->
                entry.getValue().userId() == userId && entry.getValue().type() == claimType);
    }

    @Override
    public synchronized Optional<String> findClaimedEmail(long userId, EmailClaimType claimType) {
        return emailClaims.entrySet().stream()
                .filter(entry -> entry.getValue().userId() == userId && entry.getValue().type() == claimType)
                .map(Map.Entry::getKey)
                .findFirst();
    }

    private void seed(long id, String name, String email) {
        members.put(id, new Member(
                id, name, email, null, MemberStatus.ACTIVE, 0,
                Instant.parse("2026-07-01T00:00:00Z"), null, null
        ));
        emailClaims.put(email, new EmailClaim(id, EmailClaimType.CURRENT));
    }

    private record EmailClaim(long userId, EmailClaimType type) {
    }
}
