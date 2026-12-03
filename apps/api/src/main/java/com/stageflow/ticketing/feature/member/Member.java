package com.stageflow.ticketing.feature.member;

import java.time.Instant;

public record Member(
        long id,
        String name,
        String email,
        String pendingEmail,
        MemberStatus status,
        long version,
        Instant verifiedAt,
        Instant suspendedAt,
        Instant withdrawnAt
) {
}
