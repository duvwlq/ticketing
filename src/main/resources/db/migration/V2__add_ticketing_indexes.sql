-- Query indexes for common ticketing access patterns.
-- Note:
-- - reservations.seat_id already has a unique constraint from the JPA mapping.
-- - payment_transactions.payment_key and order_id already have unique constraints from the JPA mapping.
-- This migration adds only practical read/query indexes to avoid duplicate unique indexes.

CREATE INDEX idx_schedules_event_id_start_at
    ON schedules (event_id, start_at);

CREATE INDEX idx_seats_schedule_id_status
    ON seats (schedule_id, status);

CREATE INDEX idx_reservations_user_id_reserved_at
    ON reservations (user_id, reserved_at);

CREATE INDEX idx_reservations_status_reserved_at
    ON reservations (status, reserved_at);

CREATE INDEX idx_payment_transactions_created_at
    ON payment_transactions (created_at);
