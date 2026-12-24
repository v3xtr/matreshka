package com.matreshka.chat_service.internal.repo.port;

import java.time.Instant;

public interface IRoomPresenceRepo {

    void add(String roomId, String userId, String subscription, Instant expiresAt);

    void remove(String roomId, String userId, String subscription);

    boolean isPresent(String roomId, String userId, Instant now);
}
