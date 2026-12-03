package com.stageflow.ticketing.common.security.identity;

public record ResolvedIdentityActor(
        ExternalIdentityKey key,
        PrincipalType principalType,
        Long userId
) {
}
