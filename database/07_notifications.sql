CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    type       VARCHAR(30) NOT NULL CHECK (type IN ('NEW_EVENT', 'RATE_EVENT', 'FRIEND_REQUEST')),
    payload    JSONB       NOT NULL,
    created_at TIMESTAMPTZ DEFAULT now(),
    read_at    TIMESTAMPTZ
);

CREATE INDEX idx_notifications_user_read ON notifications (user_id, read_at);

-- A user is told about the same event (or friend request) only once, even if a listener or the hourly job runs twice.
CREATE UNIQUE INDEX uq_notifications_event ON notifications (user_id, type, (payload ->> 'eventId'))
    WHERE type IN ('NEW_EVENT', 'RATE_EVENT');
CREATE UNIQUE INDEX uq_notifications_friend_request ON notifications (user_id, (payload ->> 'requestId'))
    WHERE type = 'FRIEND_REQUEST';
