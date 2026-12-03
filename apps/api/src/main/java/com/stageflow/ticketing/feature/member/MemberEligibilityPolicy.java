package com.stageflow.ticketing.feature.member;

public interface MemberEligibilityPolicy {

    void requireActiveForWrite(long userId);

    void requireReadable(long userId);

    static MemberEligibilityPolicy unrestricted() {
        return new MemberEligibilityPolicy() {
            @Override
            public void requireActiveForWrite(long userId) {
            }

            @Override
            public void requireReadable(long userId) {
            }
        };
    }
}
