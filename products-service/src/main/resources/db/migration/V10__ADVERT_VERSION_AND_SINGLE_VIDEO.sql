ALTER TABLE adverts ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

UPDATE media m
SET advert_id = NULL
WHERE m.advert_id IS NOT NULL
  AND EXISTS (SELECT 1
              FROM media newer
              WHERE newer.advert_id = m.advert_id
                AND (COALESCE(newer.published_at, newer.created_at, 'epoch'), newer.id)
                    > (COALESCE(m.published_at, m.created_at, 'epoch'), m.id));

ALTER TABLE media ADD CONSTRAINT uq_media_advert UNIQUE (advert_id) DEFERRABLE INITIALLY DEFERRED;
