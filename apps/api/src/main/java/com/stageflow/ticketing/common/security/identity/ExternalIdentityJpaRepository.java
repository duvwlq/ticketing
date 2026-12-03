package com.stageflow.ticketing.common.security.identity;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface ExternalIdentityJpaRepository extends JpaRepository<ExternalIdentityJpaEntity, Long> {

    Optional<ExternalIdentityJpaEntity> findByIssuerAndSubject(String issuer, String subject);
}
