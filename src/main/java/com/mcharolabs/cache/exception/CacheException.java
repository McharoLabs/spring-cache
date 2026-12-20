package com.mcharolabs.cache.exception;

/**
 * Base type for all errors raised by this library.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
public class CacheException extends RuntimeException {

    public CacheException(String message) {
        super(message);
    }

    public CacheException(String message, Throwable cause) {
        super(message, cause);
    }
}
