package com.stageflow.ticketing.feature.member;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import org.springframework.stereotype.Component;

@Component
public class RepositoryMemberEligibilityPolicy implements MemberEligibilityPolicy {

    private final MemberRepository members;

    public RepositoryMemberEligibilityPolicy(MemberRepository members) {
        this.members = members;
    }

    @Override
    public void requireActiveForWrite(long userId) {
        Member member = members.findByIdForUpdate(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.status() != MemberStatus.ACTIVE) {
            throw new ApiException(ErrorCode.MEMBER_NOT_ACTIVE);
        }
    }

    @Override
    public void requireReadable(long userId) {
        Member member = members.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.status() == MemberStatus.PENDING_VERIFICATION
                || member.status() == MemberStatus.WITHDRAWN) {
            throw new ApiException(ErrorCode.MEMBER_NOT_ACTIVE);
        }
    }
}
