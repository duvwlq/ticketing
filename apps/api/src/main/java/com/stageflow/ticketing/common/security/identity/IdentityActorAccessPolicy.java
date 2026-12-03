package com.stageflow.ticketing.common.security.identity;

public interface IdentityActorAccessPolicy {

    boolean canAuthenticate(long userId);
}
