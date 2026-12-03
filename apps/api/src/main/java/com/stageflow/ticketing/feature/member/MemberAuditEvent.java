package com.stageflow.ticketing.feature.member;

import java.time.Instant;

public record MemberAuditEvent(
        String actorType,
        Long actorUserId,
        String action,
        long targetUserId,
        String reason,
        Instant createdAt
) {
}
