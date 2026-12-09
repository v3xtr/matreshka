-- Video processing saga state. Existing rows are already published, so they start as READY.
ALTER TABLE media ADD COLUMN IF NOT EXISTS status VARCHAR(16) NOT NULL DEFAULT 'READY';

CREATE INDEX IF NOT EXISTS idx_media_status_created_at ON media (status, created_at);
