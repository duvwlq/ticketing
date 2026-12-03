package com.stageflow.ticketing.feature.member;

import com.stageflow.ticketing.common.security.identity.IdentityActorAccessPolicy;
import org.springframework.stereotype.Component;

@Component
public class MemberIdentityActorAccessPolicy implements IdentityActorAccessPolicy {

    private final MemberRepository members;

    public MemberIdentityActorAccessPolicy(MemberRepository members) {
        this.members = members;
    }

    @Override
    public boolean canAuthenticate(long userId) {
        return members.findById(userId)
                .map(member -> member.status() != MemberStatus.WITHDRAWN)
                .orElse(false);
    }
}
