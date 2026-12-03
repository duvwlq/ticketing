package com.stageflow.ticketing.common.security.identity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("memory")
public class InMemoryExternalIdentityRepository implements ExternalIdentityRepository {

    private final List<ExternalIdentity> identities;

    public InMemoryExternalIdentityRepository(
            @Value("${ticketing.identity.issuer-uri:https://issuer.stageflow.test}") String issuer
    ) {
        identities = new ArrayList<>(List.of(
                new ExternalIdentity(new ExternalIdentityKey(issuer, "stageflow-user-11"), PrincipalType.USER, 11L),
                new ExternalIdentity(new ExternalIdentityKey(issuer, "stageflow-user-12"), PrincipalType.USER, 12L),
                new ExternalIdentity(new ExternalIdentityKey(issuer, "stageflow-user-13"), PrincipalType.USER, 13L),
                new ExternalIdentity(new ExternalIdentityKey(issuer, "stageflow-operator"), PrincipalType.OPERATOR, null)
        ));
    }

    @Override
    public synchronized Optional<ExternalIdentity> findByKey(ExternalIdentityKey key) {
        return identities.stream()
                .filter(identity -> identity.key().equals(key))
                .findFirst();
    }

    @Override
    public synchronized void create(ExternalIdentity identity) {
        if (findByKey(identity.key()).isPresent()) {
            throw new IllegalStateException("External identity already exists");
        }
        identities.add(identity);
    }
}
