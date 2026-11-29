CREATE TABLE users (
    id VARCHAR(255) PRIMARY KEY
);

CREATE TABLE media (
    id UUID PRIMARY KEY,
    file_name VARCHAR(512) NOT NULL UNIQUE,
    s3_key VARCHAR(512) NOT NULL UNIQUE,
    url TEXT NOT NULL,
    cdn_url VARCHAR(2048),
    type VARCHAR(50) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    user_id VARCHAR(255) NOT NULL,
    thumbnail_url VARCHAR(2048),
    published_at TIMESTAMP,
    processed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_media_user_id ON media(user_id);
CREATE INDEX idx_media_user_type ON media(user_id, type);