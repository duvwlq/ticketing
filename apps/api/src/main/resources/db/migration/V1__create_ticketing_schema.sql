create table events (
    id bigint primary key,
    title varchar(200) not null,
    venue varchar(200) not null,
    booking_open_at datetime(6) not null,
    booking_close_at datetime(6) not null,
    constraint ck_events_booking_window
        check (booking_open_at <= booking_close_at)
) engine = InnoDB;

create table schedules (
    id bigint primary key,
    event_id bigint not null,
    starts_at datetime(6) not null,
    booking_start_at datetime(6) not null,
    constraint fk_schedules_event foreign key (event_id) references events (id),
    constraint ck_schedules_start_after_booking
        check (booking_start_at < starts_at)
) engine = InnoDB;

create index ix_schedules_event_id on schedules (event_id);

create table seats (
    id bigint primary key,
    schedule_id bigint not null,
    seat_number varchar(50) not null,
    grade varchar(50) not null,
    price bigint not null,
    status varchar(20) not null,
    constraint fk_seats_schedule foreign key (schedule_id) references schedules (id),
    constraint uq_seats_schedule_number unique (schedule_id, seat_number),
    constraint ck_seats_price_positive check (price > 0),
    constraint ck_seats_status check (status in ('AVAILABLE', 'HELD', 'SOLD'))
) engine = InnoDB;

create index ix_seats_schedule_id on seats (schedule_id);

create table users (
    id bigint auto_increment primary key,
    name varchar(100) not null,
    email varchar(320) not null,
    constraint uq_users_email unique (email)
) engine = InnoDB;

create table queue_entries (
    token varchar(100) primary key,
    event_id bigint not null,
    user_id bigint not null,
    position bigint not null,
    status varchar(20) not null,
    entered_at datetime(6) not null,
    expires_at datetime(6) not null,
    active_user_id bigint generated always as (
        case when status in ('WAITING', 'ALLOWED') then user_id else null end
    ) stored,
    constraint fk_queue_entries_event foreign key (event_id) references events (id),
    constraint fk_queue_entries_user foreign key (user_id) references users (id),
    constraint uq_queue_entries_event_position unique (event_id, position),
    constraint uq_active_queue_entry unique (event_id, active_user_id),
    constraint ck_queue_entries_position_positive check (position > 0),
    constraint ck_queue_entries_status
        check (status in ('WAITING', 'ALLOWED', 'EXPIRED', 'CONSUMED')),
    constraint ck_queue_entries_expiration check (entered_at < expires_at)
) engine = InnoDB;

create index ix_queue_entries_admission
    on queue_entries (event_id, status, position);

create index ix_queue_entries_expiration
    on queue_entries (status, expires_at);

create table reservations (
    id bigint auto_increment primary key,
    user_id bigint not null,
    seat_id bigint not null,
    status varchar(20) not null,
    reserved_at datetime(6) not null,
    expires_at datetime(6) not null,
    pending_seat_id bigint generated always as (
        case when status = 'PENDING' then seat_id else null end
    ) stored,
    pending_user_id bigint generated always as (
        case when status = 'PENDING' then user_id else null end
    ) stored,
    constraint fk_reservations_user foreign key (user_id) references users (id),
    constraint fk_reservations_seat foreign key (seat_id) references seats (id),
    constraint uq_pending_reservation_seat unique (pending_seat_id),
    constraint uq_pending_reservation_user unique (pending_user_id),
    constraint ck_reservations_status
        check (status in ('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    constraint ck_reservations_expiration check (reserved_at < expires_at)
) engine = InnoDB;

alter table reservations auto_increment = 901;

create index ix_reservations_expiration
    on reservations (status, expires_at);
