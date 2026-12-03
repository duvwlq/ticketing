package com.stageflow.ticketing.common.security.identity;

public record ExternalIdentityKey(String issuer, String subject) {

    public ExternalIdentityKey {
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException("issuer must not be blank");
        }
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("subject must not be blank");
        }
    }
}
