create table external_identities (
    id bigint auto_increment primary key,
    issuer varchar(500) not null,
    subject varchar(200) not null,
    principal_type varchar(20) not null,
    user_id bigint,
    constraint fk_external_identities_user foreign key (user_id) references users (id),
    constraint uq_external_identities_issuer_subject unique (issuer, subject),
    constraint ck_external_identities_principal_type
        check (principal_type in ('USER', 'OPERATOR')),
    constraint ck_external_identities_user_shape
        check (
            (principal_type = 'USER' and user_id is not null)
            or (principal_type = 'OPERATOR' and user_id is null)
        )
) engine = InnoDB;

create index ix_external_identities_user_id
    on external_identities (user_id);
