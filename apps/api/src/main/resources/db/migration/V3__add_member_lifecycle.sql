alter table users
    modify column name varchar(100) null,
    modify column email varchar(320) null,
    add column pending_email varchar(320),
    add column status varchar(30) not null default 'ACTIVE',
    add column version bigint not null default 0,
    add column verified_at datetime(6),
    add column suspended_at datetime(6),
    add column withdrawn_at datetime(6);

alter table users auto_increment = 1001;

update users
set verified_at = '2026-07-01 00:00:00'
where verified_at is null;

alter table users
    add constraint ck_users_member_status
        check (status in ('PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'WITHDRAWN')),
    add constraint ck_users_withdrawn_profile
        check (status <> 'WITHDRAWN' or (name is null and email is null and pending_email is null));

create table member_email_claims (
    canonical_email varchar(320) primary key,
    user_id bigint not null,
    claim_type varchar(20) not null,
    constraint fk_member_email_claims_user foreign key (user_id) references users (id),
    constraint uq_member_email_claims_user_type unique (user_id, claim_type),
    constraint ck_member_email_claim_type check (claim_type in ('CURRENT', 'PENDING'))
) engine = InnoDB;

create table member_email_locks (
    canonical_email varchar(320) primary key
) engine = InnoDB;

insert into member_email_claims (canonical_email, user_id, claim_type)
select lower(email), id, 'CURRENT'
from users
where email is not null;

create table member_verification_challenges (
    user_id bigint primary key,
    token_digest varchar(64) not null,
    generation bigint not null,
    issued_at datetime(6) not null,
    expires_at datetime(6) not null,
    consumed_at datetime(6),
    constraint fk_member_verification_user foreign key (user_id) references users (id),
    constraint ck_member_verification_generation check (generation > 0),
    constraint ck_member_verification_expiration check (issued_at < expires_at)
) engine = InnoDB;

create unique index uq_member_verification_digest
    on member_verification_challenges (token_digest);

create table member_audit_events (
    id bigint auto_increment primary key,
    actor_type varchar(30) not null,
    actor_user_id bigint,
    action varchar(50) not null,
    target_user_id bigint not null,
    reason varchar(500),
    created_at datetime(6) not null,
    constraint fk_member_audit_target foreign key (target_user_id) references users (id),
    constraint ck_member_audit_actor_type
        check (actor_type in ('OPERATOR', 'MEMBER', 'SYSTEM'))
) engine = InnoDB;

create index ix_member_audit_target
    on member_audit_events (target_user_id, created_at);
