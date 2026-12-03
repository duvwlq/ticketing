package com.stageflow.ticketing.feature.member;

import java.time.Instant;

public record MemberResponse(
        long memberId,
        String name,
        String email,
        String pendingEmail,
        MemberStatus status,
        long version,
        Instant verifiedAt,
        Instant suspendedAt,
        Instant withdrawnAt
) {
    public static MemberResponse from(Member member) {
        return new MemberResponse(
                member.id(), member.name(), member.email(), member.pendingEmail(),
                member.status(), member.version(), member.verifiedAt(),
                member.suspendedAt(), member.withdrawnAt()
        );
    }
}
