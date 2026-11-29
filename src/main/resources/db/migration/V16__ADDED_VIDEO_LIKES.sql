CREATE TABLE IF NOT EXISTS video_likes (
    id UUID PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL,
    video_id UUID NOT NULL,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT fk_video_likes_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_video_likes_video FOREIGN KEY (video_id) REFERENCES videos(id) ON DELETE CASCADE
);

DELETE FROM video_likes a
    USING video_likes b
WHERE a.user_id = b.user_id
  AND a.video_id = b.video_id
  AND a.id > b.id;

ALTER TABLE video_likes
    ADD CONSTRAINT uq_video_likes_user_video UNIQUE (user_id, video_id);
