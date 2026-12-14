CREATE INDEX IF NOT EXISTS idx_participations_user_status_event
    ON participations (user_id, status, event_id);

CREATE INDEX IF NOT EXISTS idx_participations_event_status_user
    ON participations (event_id, status, user_id);
