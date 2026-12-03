package com.stageflow.ticketing.common.security.identity;

import java.util.Optional;

public interface ExternalIdentityRepository {

    Optional<ExternalIdentity> findByKey(ExternalIdentityKey key);

    void create(ExternalIdentity identity);
}
