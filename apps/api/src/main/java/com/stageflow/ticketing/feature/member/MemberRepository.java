package com.stageflow.ticketing.feature.member;

import com.stageflow.ticketing.feature.user.UserRepository;
import java.time.Instant;
import java.util.Optional;

public interface MemberRepository extends UserRepository {

    Member create(String name, String email, String pendingEmail, MemberStatus status);

    void deleteUnprovisioned(long userId);

    Optional<Member> findById(long userId);

    Optional<Member> findByIdForUpdate(long userId);

    Optional<Member> changeStatus(
            long userId,
            long expectedVersion,
            MemberStatus expectedStatus,
            MemberStatus targetStatus,
            Instant transitionedAt
    );

    Optional<Member> updateProfile(
            long userId,
            long expectedVersion,
            String name,
            String email,
            String pendingEmail,
            MemberStatus status,
            Instant verifiedAt
    );

    Optional<Member> withdraw(long userId, long expectedVersion, Instant withdrawnAt);

    boolean claimEmail(long userId, String canonicalEmail, EmailClaimType claimType);

    void releaseEmail(long userId, EmailClaimType claimType);

    Optional<String> findClaimedEmail(long userId, EmailClaimType claimType);
}
