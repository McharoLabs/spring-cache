package com.mcharolabs.cache.support;

import com.mcharolabs.cache.model.CacheEntity;
import com.mcharolabs.cache.service.CacheService;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Test double that keeps entries in a map. */
public class InMemoryCacheService implements CacheService {

    public final Map<String, CacheEntity> store = new ConcurrentHashMap<>();

    @Override
    public <T extends CacheEntity> Optional<T> get(String key, Class<T> type) {
        return Optional.ofNullable(store.get(key)).map(type::cast);
    }

    @Override
    public <T extends CacheEntity> T set(String key, T value) {
        store.put(key, value);
        return value;
    }

    @Override
    public boolean delete(String key) {
        return store.remove(key) != null;
    }

    @Override
    public boolean exists(String key) {
        return store.containsKey(key);
    }

    @Override
    public long clear() {
        int size = store.size();
        store.clear();
        return size;
    }
}
