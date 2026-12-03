create table payment_orders (
    id bigint auto_increment primary key,
    reservation_id bigint not null,
    user_id bigint not null,
    seat_id bigint not null,
    amount bigint not null,
    currency char(3) not null,
    status varchar(40) not null,
    created_at datetime(6) not null,
    updated_at datetime(6) not null,
    constraint fk_payment_orders_reservation
        foreign key (reservation_id) references reservations (id),
    constraint fk_payment_orders_user foreign key (user_id) references users (id),
    constraint fk_payment_orders_seat foreign key (seat_id) references seats (id),
    constraint uq_payment_orders_reservation unique (reservation_id),
    constraint ck_payment_orders_amount check (amount > 0),
    constraint ck_payment_orders_currency check (currency = 'KRW'),
    constraint ck_payment_orders_status check (status in (
        'PROCESSING', 'PAYMENT_FAILED', 'PAID', 'CANCEL_PENDING',
        'CANCELLED', 'COMPENSATION_REQUIRED', 'MANUAL_REVIEW'
    ))
) engine = InnoDB;

create table payment_attempts (
    id bigint auto_increment primary key,
    order_id bigint not null,
    attempt_number integer not null,
    provider_request_id varchar(100) not null,
    status varchar(20) not null,
    provider_payment_id varchar(100) null,
    reconciliation_attempts integer not null default 0,
    next_reconcile_at datetime(6) null,
    lease_token varchar(64) null,
    lease_until datetime(6) null,
    created_at datetime(6) not null,
    updated_at datetime(6) not null,
    constraint fk_payment_attempts_order
        foreign key (order_id) references payment_orders (id),
    constraint uq_payment_attempt_number unique (order_id, attempt_number),
    constraint uq_payment_provider_request unique (provider_request_id),
    constraint uq_payment_provider_payment unique (provider_payment_id),
    constraint ck_payment_attempt_number check (attempt_number > 0),
    constraint ck_payment_attempt_reconciliation
        check (reconciliation_attempts between 0 and 5),
    constraint ck_payment_attempt_status check (status in (
        'REQUESTED', 'APPROVED', 'DECLINED', 'UNKNOWN', 'FAILED'
    ))
) engine = InnoDB;

create index ix_payment_attempts_reconcile
    on payment_attempts (status, next_reconcile_at);

create table payments (
    id bigint auto_increment primary key,
    order_id bigint not null,
    provider_payment_id varchar(100) not null,
    amount bigint not null,
    currency char(3) not null,
    status varchar(40) not null,
    refunded_amount bigint not null default 0,
    captured_at datetime(6) not null,
    updated_at datetime(6) not null,
    constraint fk_payments_order foreign key (order_id) references payment_orders (id),
    constraint uq_payments_order unique (order_id),
    constraint uq_payments_provider_payment unique (provider_payment_id),
    constraint ck_payments_amount check (amount > 0),
    constraint ck_payments_currency check (currency = 'KRW'),
    constraint ck_payments_refunded check (
        refunded_amount >= 0 and refunded_amount <= amount
    ),
    constraint ck_payments_status check (status in (
        'CAPTURED', 'REFUND_PENDING', 'REFUNDED',
        'COMPENSATION_REQUIRED', 'MANUAL_REVIEW'
    ))
) engine = InnoDB;

create table payment_refunds (
    id bigint auto_increment primary key,
    payment_id bigint not null,
    provider_refund_request_id varchar(100) not null,
    provider_refund_id varchar(100) null,
    amount bigint not null,
    status varchar(20) not null,
    reconciliation_attempts integer not null default 0,
    next_reconcile_at datetime(6) null,
    lease_token varchar(64) null,
    lease_until datetime(6) null,
    created_at datetime(6) not null,
    updated_at datetime(6) not null,
    constraint fk_payment_refunds_payment foreign key (payment_id) references payments (id),
    constraint uq_payment_refunds_payment unique (payment_id),
    constraint uq_payment_refund_request unique (provider_refund_request_id),
    constraint uq_payment_provider_refund unique (provider_refund_id),
    constraint ck_payment_refunds_amount check (amount > 0),
    constraint ck_payment_refunds_reconciliation
        check (reconciliation_attempts between 0 and 5),
    constraint ck_payment_refunds_status check (status in (
        'REQUESTED', 'UNKNOWN', 'SUCCEEDED', 'FAILED', 'MANUAL_REVIEW'
    ))
) engine = InnoDB;

create index ix_payment_refunds_reconcile
    on payment_refunds (status, next_reconcile_at);

create table payment_idempotency (
    key_hash char(64) primary key,
    request_hash char(64) not null,
    operation varchar(30) not null,
    resource_id bigint not null,
    created_at datetime(6) not null,
    expires_at datetime(6) not null,
    constraint fk_payment_idempotency_order
        foreign key (resource_id) references payment_orders (id),
    constraint ck_payment_idempotency_operation
        check (operation in ('INITIATE', 'RETRY', 'CANCEL')),
    constraint ck_payment_idempotency_expiry check (created_at < expires_at)
) engine = InnoDB;

create index ix_payment_idempotency_expiry on payment_idempotency (expires_at);

create table payment_webhook_events (
    event_id varchar(100) primary key,
    payload_digest char(64) not null,
    event_type varchar(40) not null,
    application_status varchar(20) not null,
    signed_at datetime(6) not null,
    received_at datetime(6) not null,
    applied_at datetime(6) null,
    constraint ck_payment_webhook_application_status check (
        application_status in ('APPLIED', 'IGNORED', 'DEFERRED')
    )
) engine = InnoDB;

create table payment_operator_actions (
    id bigint auto_increment primary key,
    order_id bigint not null,
    actor varchar(120) not null,
    action varchar(30) not null,
    reason varchar(500) not null,
    created_at datetime(6) not null,
    constraint fk_payment_operator_actions_order
        foreign key (order_id) references payment_orders (id),
    constraint ck_payment_operator_action
        check (action in ('REQUEUE_MANUAL_REVIEW'))
) engine = InnoDB;

create index ix_payment_operator_actions_order
    on payment_operator_actions (order_id, created_at);
