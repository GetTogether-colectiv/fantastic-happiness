BEGIN;

ALTER TABLE calendar_connections
    ADD COLUMN IF NOT EXISTS generation UUID NOT NULL DEFAULT gen_random_uuid();

COMMIT;
