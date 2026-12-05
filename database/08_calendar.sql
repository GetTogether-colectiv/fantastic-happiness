CREATE TABLE calendar_connections (
    user_id       BIGINT PRIMARY KEY,
    google_email  VARCHAR(255),
    access_token  TEXT NOT NULL,
    refresh_token TEXT NOT NULL,
    expires_at    TIMESTAMPTZ NOT NULL,
    generation    UUID NOT NULL DEFAULT gen_random_uuid(),
    connected_at  TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE calendar_oauth_states (
    id               UUID PRIMARY KEY,
    browser_verifier UUID NOT NULL,
    expires_at       TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_calendar_oauth_states_expiry ON calendar_oauth_states (expires_at);
