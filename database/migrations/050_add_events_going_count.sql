BEGIN;

ALTER TABLE events
    ADD COLUMN IF NOT EXISTS going_count INT NOT NULL DEFAULT 0 CHECK (going_count >= 0);

UPDATE events
SET going_count = going.total
FROM (SELECT event_id, count(*) AS total FROM participations WHERE status = 'GOING' GROUP BY event_id) going
WHERE events.id = going.event_id;

COMMIT;
