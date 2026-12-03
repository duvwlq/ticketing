package com.stageflow.ticketing.common.security.identity;

import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("db")
@Transactional
public class JpaExternalIdentityRepository implements ExternalIdentityRepository {

    private final ExternalIdentityJpaRepository repository;

    public JpaExternalIdentityRepository(ExternalIdentityJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<ExternalIdentity> findByKey(ExternalIdentityKey key) {
        return repository.findByIssuerAndSubject(key.issuer(), key.subject())
                .map(ExternalIdentityJpaEntity::toDomain);
    }

    @Override
    public void create(ExternalIdentity identity) {
        repository.saveAndFlush(new ExternalIdentityJpaEntity(identity));
    }
}
