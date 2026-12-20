package com.mcharolabs.cache.support.sample;

import com.mcharolabs.cache.repository.CacheRepository;

public interface UserSessionRepository extends CacheRepository<String, UserSession> {

    @Override
    default String getKey(String sessionId) {
        return "session:" + sessionId;
    }
}
