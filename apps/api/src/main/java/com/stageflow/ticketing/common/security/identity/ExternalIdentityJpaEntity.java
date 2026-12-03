package com.stageflow.ticketing.common.security.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "external_identities",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_external_identities_issuer_subject",
                columnNames = {"issuer", "subject"}
        )
)
public class ExternalIdentityJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 500)
    private String issuer;

    @Column(nullable = false, length = 200)
    private String subject;

    @Enumerated(EnumType.STRING)
    @Column(name = "principal_type", nullable = false, length = 20)
    private PrincipalType principalType;

    @Column(name = "user_id")
    private Long userId;

    protected ExternalIdentityJpaEntity() {
    }

    ExternalIdentityJpaEntity(ExternalIdentity identity) {
        this.issuer = identity.key().issuer();
        this.subject = identity.key().subject();
        this.principalType = identity.principalType();
        this.userId = identity.userId();
    }

    ExternalIdentity toDomain() {
        return new ExternalIdentity(new ExternalIdentityKey(issuer, subject), principalType, userId);
    }
}
