package com.matreshla.vk_oauth.internal.repo.port;

import java.time.Duration;
import java.util.Optional;

public interface ITokenCacheRepo {
    void save(String key, String value, Duration ttl);

    Optional<String> getAndRemove(String key);
}
