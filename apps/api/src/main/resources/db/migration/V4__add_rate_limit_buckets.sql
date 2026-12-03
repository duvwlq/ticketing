create table rate_limit_buckets (
    bucket_key char(64) not null,
    policy varchar(30) not null,
    window_kind varchar(20) not null,
    window_started_at datetime(6) not null,
    expires_at datetime(6) not null,
    consumed integer not null,
    primary key (bucket_key, window_kind),
    constraint ck_rate_limit_policy check (
        policy in ('PUBLIC_READ', 'PUBLIC_TOKEN', 'USER_READ', 'USER_WRITE', 'OPERATOR')
    ),
    constraint ck_rate_limit_window_kind check (window_kind in ('burst', 'sustained')),
    constraint ck_rate_limit_consumed_non_negative check (consumed >= 0),
    constraint ck_rate_limit_expiry check (window_started_at < expires_at)
) engine = InnoDB;

create index ix_rate_limit_buckets_expiry on rate_limit_buckets (expires_at);
