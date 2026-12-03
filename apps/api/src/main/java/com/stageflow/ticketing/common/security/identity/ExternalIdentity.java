package com.stageflow.ticketing.common.security.identity;

public record ExternalIdentity(
        ExternalIdentityKey key,
        PrincipalType principalType,
        Long userId
) {

    public String issuer() {
        return key.issuer();
    }

    public String subject() {
        return key.subject();
    }
}
