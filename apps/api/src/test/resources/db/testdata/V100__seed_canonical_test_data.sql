insert into events (
    id,
    title,
    venue,
    booking_open_at,
    booking_close_at
) values (
    1,
    'StageFlow Live',
    'Seoul Arena',
    '2026-07-01 10:00:00',
    '2026-07-05 10:00:00'
);

insert into schedules (
    id,
    event_id,
    starts_at,
    booking_start_at
) values (
    101,
    1,
    '2026-07-01 19:00:00',
    '2026-07-01 10:00:00'
);

insert into seats (
    id,
    schedule_id,
    seat_number,
    grade,
    price,
    status
)
values
    (301, 101, 'A-01', 'VIP', 120000, 'AVAILABLE'),
    (302, 101, 'A-02', 'VIP', 120000, 'AVAILABLE'),
    (303, 101, 'A-03', 'VIP', 120000, 'AVAILABLE'),
    (304, 101, 'A-04', 'VIP', 120000, 'AVAILABLE'),
    (305, 101, 'A-05', 'VIP', 120000, 'AVAILABLE'),
    (306, 101, 'A-06', 'VIP', 120000, 'AVAILABLE'),
    (307, 101, 'A-07', 'VIP', 120000, 'AVAILABLE'),
    (308, 101, 'A-08', 'VIP', 120000, 'AVAILABLE'),
    (309, 101, 'A-09', 'VIP', 120000, 'AVAILABLE'),
    (310, 101, 'A-10', 'VIP', 120000, 'AVAILABLE');

insert into users (id, name, email) values
    (11, 'Demo User A', 'demo-a@stageflow.com'),
    (12, 'Demo User B', 'demo-b@stageflow.com'),
    (13, 'Demo User C', 'demo-c@stageflow.com');

insert into external_identities (issuer, subject, principal_type, user_id) values
    ('https://issuer.stageflow.test', 'stageflow-user-11', 'USER', 11),
    ('https://issuer.stageflow.test', 'stageflow-user-12', 'USER', 12),
    ('https://issuer.stageflow.test', 'stageflow-user-13', 'USER', 13),
    ('https://issuer.stageflow.test', 'stageflow-operator', 'OPERATOR', null);
