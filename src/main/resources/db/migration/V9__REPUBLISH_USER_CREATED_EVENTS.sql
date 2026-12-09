-- user.created events used to be published to user-notifications-topic, which no service consumes,
-- so VK users were never created in profile/chat/feed/media/products. Re-publish them to user.created.
-- Consumers skip users that already exist, so a replay is safe.
UPDATE outbox_events SET is_processed = FALSE WHERE topic = 'user.created';
