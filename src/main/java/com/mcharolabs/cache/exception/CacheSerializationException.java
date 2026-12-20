package com.mcharolabs.cache.exception;

/**
 * Thrown when a value cannot be written to or read from JSON.
 *
 * <p>The message names the cache key but never contains the cached value, so it is safe to log.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
public class CacheSerializationException extends CacheException {

    public CacheSerializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
