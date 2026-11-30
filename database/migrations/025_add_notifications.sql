BEGIN;

CREATE TABLE IF NOT EXISTS notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    type       VARCHAR(30) NOT NULL CHECK (type IN ('NEW_EVENT', 'RATE_EVENT', 'FRIEND_REQUEST')),
    payload    JSONB       NOT NULL,
    created_at TIMESTAMPTZ DEFAULT now(),
    read_at    TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_notifications_user_read ON notifications (user_id, read_at);

CREATE UNIQUE INDEX IF NOT EXISTS uq_notifications_event ON notifications (user_id, type, (payload ->> 'eventId'))
    WHERE type IN ('NEW_EVENT', 'RATE_EVENT');
CREATE UNIQUE INDEX IF NOT EXISTS uq_notifications_friend_request ON notifications (user_id, (payload ->> 'requestId'))
    WHERE type = 'FRIEND_REQUEST';

COMMIT;
