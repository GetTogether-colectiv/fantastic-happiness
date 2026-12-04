BEGIN;

CREATE TABLE IF NOT EXISTS calendar_oauth_states (
    id               UUID PRIMARY KEY,
    browser_verifier UUID NOT NULL,
    expires_at       TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_calendar_oauth_states_expiry ON calendar_oauth_states (expires_at);

COMMIT;
