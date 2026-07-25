CREATE TABLE bookings (
    id         UUID PRIMARY KEY,
    room_id    UUID         NOT NULL REFERENCES rooms(id),
    user_id    UUID         NOT NULL REFERENCES users(id),
    title      VARCHAR(255) NOT NULL,
    start_time TIMESTAMPTZ  NOT NULL,
    end_time   TIMESTAMPTZ  NOT NULL,
    status     VARCHAR(20)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT end_after_start CHECK (end_time > start_time)
);

CREATE INDEX idx_bookings_room_id ON bookings (room_id);
CREATE INDEX idx_bookings_user_id ON bookings (user_id);
CREATE INDEX idx_bookings_room_time_range ON bookings (room_id, start_time, end_time);
