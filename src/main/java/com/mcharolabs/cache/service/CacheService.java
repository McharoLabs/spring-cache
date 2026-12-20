package com.mcharolabs.cache.service;

import com.mcharolabs.cache.model.CacheEntity;
import java.util.Optional;

/**
 * Low-level cache operations. Keys passed here are relative: the configured prefix is added for you.
 *
 * <p>Most applications use a {@link com.mcharolabs.cache.repository.CacheRepository} instead.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
public interface CacheService {

    /**
     * Reads a value.
     *
     * @return the value, or empty when the key is missing or expired
     * @throws com.mcharolabs.cache.exception.InvalidCacheKeyException if the key is invalid
     * @throws com.mcharolabs.cache.exception.CacheSerializationException if the stored JSON cannot be read as {@code type}
     */
    <T extends CacheEntity> Optional<T> get(String key, Class<T> type);

    /**
     * Writes a value, keeping the original {@code createdAt} if the key already exists and setting
     * {@code updatedAt} to now.
     *
     * @return the same instance, with its timestamps updated
     * @throws IllegalArgumentException if {@code value} is null or its {@code ttlSeconds} is negative
     */
    <T extends CacheEntity> T set(String key, T value);

    /** @return {@code true} if a key was deleted */
    boolean delete(String key);

    /** @return {@code true} if the key exists, without reading its value */
    boolean exists(String key);

    /**
     * Deletes every key under the configured prefix, using {@code SCAN} so Redis is never blocked.
     *
     * @return the number of keys deleted
     * @throws IllegalStateException if no prefix is configured and
     *         {@code mcharolabs.cache.allow-clear-without-prefix} is not {@code true}
     */
    long clear();
}
