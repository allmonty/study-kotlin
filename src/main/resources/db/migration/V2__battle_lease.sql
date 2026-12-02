-- When a worker claimed the battle. A FIGHTING battle older than the lease belongs to a crashed worker.
ALTER TABLE battles ADD COLUMN claimed_at timestamptz;
