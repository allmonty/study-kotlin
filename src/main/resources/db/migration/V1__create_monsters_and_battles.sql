-- Flyway runs each migration once, under a lock, so many replicas can start at the same time.
-- No foreign key from battles to monsters: modules own their tables and talk through code, not joins.
CREATE TABLE IF NOT EXISTS monsters (
    id      uuid PRIMARY KEY,
    name    text NOT NULL,
    element text NOT NULL,
    hp      int  NOT NULL,
    attack  int  NOT NULL,
    defense int  NOT NULL,
    speed   int  NOT NULL
);

CREATE TABLE IF NOT EXISTS battles (
    id            uuid PRIMARY KEY,
    challenger_id uuid        NOT NULL,
    defender_id   uuid        NOT NULL,
    status        text        NOT NULL,
    log           text[]      NOT NULL DEFAULT '{}',
    winner_id     uuid,
    queued_at     timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS battles_queue ON battles (queued_at) WHERE status = 'QUEUED';
