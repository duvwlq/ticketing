package com.stageflow.ticketing.common.security.identity;

import java.util.Optional;

public interface IdentityActorResolver {

    Optional<ResolvedIdentityActor> resolve(
            ExternalIdentityKey key,
            PrincipalType claimedPrincipalType
    );
}
