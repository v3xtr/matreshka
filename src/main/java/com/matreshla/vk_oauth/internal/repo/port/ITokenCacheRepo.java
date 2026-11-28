package com.matreshla.vk_oauth.internal.repo.port;

import java.time.Duration;
import java.util.Optional;

public interface ITokenCacheRepo {
    void saveToken(String key, String value);

    void save(String key, String value, Duration ttl);

    Optional<String> getAndRemove(String key);
}
