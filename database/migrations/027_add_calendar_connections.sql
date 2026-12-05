BEGIN;

CREATE TABLE IF NOT EXISTS calendar_connections (
    user_id       BIGINT PRIMARY KEY,
    google_email  VARCHAR(255),
    access_token  TEXT NOT NULL,
    refresh_token TEXT NOT NULL,
    expires_at    TIMESTAMPTZ NOT NULL,
    connected_at  TIMESTAMPTZ DEFAULT now()
);

COMMIT;
