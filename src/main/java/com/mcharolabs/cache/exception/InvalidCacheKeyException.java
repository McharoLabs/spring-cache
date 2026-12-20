package com.mcharolabs.cache.exception;

/**
 * Thrown when a cache key is null, blank, too long or contains whitespace or control characters.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
public class InvalidCacheKeyException extends CacheException {

    public InvalidCacheKeyException(String message) {
        super(message);
    }
}
