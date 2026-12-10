ALTER TABLE events DROP CONSTRAINT events_organizer_id_fkey;
ALTER TABLE participations DROP CONSTRAINT participations_user_id_fkey;
ALTER TABLE users RENAME TO legacy_users;
ALTER TABLE events ALTER COLUMN public_location DROP NOT NULL;
ALTER TABLE events ADD COLUMN latitude DOUBLE PRECISION;
ALTER TABLE events ADD COLUMN longitude DOUBLE PRECISION;
ALTER TABLE events ADD CONSTRAINT event_place CHECK (
    (public_location IS NOT NULL AND length(trim(public_location)) > 0) OR latitude IS NOT NULL
);
ALTER TABLE events ADD CONSTRAINT event_coordinates CHECK (
    (latitude IS NULL AND longitude IS NULL) OR
    (latitude IS NOT NULL AND longitude IS NOT NULL AND latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
);
CREATE TABLE outbox (
    id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL UNIQUE,
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    correlation_id VARCHAR(100) NOT NULL,
    published_at TIMESTAMPTZ,
    lease_token UUID,
    lease_until TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX outbox_pending ON outbox (next_attempt_at, created_at) WHERE published_at IS NULL;
CREATE TABLE command_receipts (
    id VARCHAR(150) PRIMARY KEY,
    fingerprint VARCHAR(64) NOT NULL,
    response TEXT NOT NULL
);
