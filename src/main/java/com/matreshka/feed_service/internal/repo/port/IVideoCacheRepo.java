package com.matreshka.feed_service.internal.repo.port;

public interface IVideoCacheRepo {
    void addView(String videoId, String userId);

    boolean hasViewed(String videoId, String userId);
}
