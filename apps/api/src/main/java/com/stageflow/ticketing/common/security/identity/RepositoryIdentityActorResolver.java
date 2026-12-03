package com.stageflow.ticketing.common.security.identity;

import java.util.Optional;
import io.micrometer.observation.ObservationRegistry;
import com.stageflow.ticketing.common.observability.SafeObservation;
import org.springframework.stereotype.Component;

@Component
public class RepositoryIdentityActorResolver implements IdentityActorResolver {

    private final ExternalIdentityRepository identityRepository;
    private final IdentityActorAccessPolicy accessPolicy;
    private final ObservationRegistry observationRegistry;

    public RepositoryIdentityActorResolver(
            ExternalIdentityRepository identityRepository,
            IdentityActorAccessPolicy accessPolicy,
            ObservationRegistry observationRegistry
    ) {
        this.identityRepository = identityRepository;
        this.accessPolicy = accessPolicy;
        this.observationRegistry = observationRegistry;
    }

    @Override
    public Optional<ResolvedIdentityActor> resolve(
            ExternalIdentityKey key,
            PrincipalType claimedPrincipalType
    ) {
        return SafeObservation.observe(
                observationRegistry,
                "stageflow.identity.resolve",
                "principal_type",
                claimedPrincipalType.name(),
                () -> identityRepository.findByKey(key)
                        .filter(identity -> identity.principalType() == claimedPrincipalType)
                        .filter(identity -> validActorShape(identity, claimedPrincipalType))
                        .filter(identity -> claimedPrincipalType == PrincipalType.OPERATOR
                                || accessPolicy.canAuthenticate(identity.userId()))
                        .map(identity -> new ResolvedIdentityActor(
                                identity.key(),
                                identity.principalType(),
                                identity.userId()
                        ))
        );
    }

    private boolean validActorShape(ExternalIdentity identity, PrincipalType principalType) {
        return switch (principalType) {
            case USER -> identity.userId() != null;
            case OPERATOR -> identity.userId() == null;
        };
    }
}
