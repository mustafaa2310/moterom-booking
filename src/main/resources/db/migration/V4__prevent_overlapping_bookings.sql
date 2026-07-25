-- Belt-and-braces guarantee against double-booking: instead of relying only on an
-- application-level check (which can race under concurrent requests), we enforce
-- "no two CONFIRMED bookings for the same room may overlap in time" as a database
-- constraint. Postgres can express this as a GiST exclusion constraint over a
-- range type, which is checked atomically by the database on every insert/update.

CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE bookings
    ADD COLUMN time_range TSTZRANGE GENERATED ALWAYS AS (tstzrange(start_time, end_time, '[)')) STORED;

ALTER TABLE bookings
    ADD CONSTRAINT no_overlapping_confirmed_bookings
    EXCLUDE USING gist (room_id WITH =, time_range WITH &&)
    WHERE (status = 'CONFIRMED');
