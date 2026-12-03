package com.stageflow.ticketing.feature.member;

import java.util.List;

public interface MemberAuditRepository {

    void append(MemberAuditEvent event);

    List<MemberAuditEvent> findByTargetUserId(long targetUserId);
}
