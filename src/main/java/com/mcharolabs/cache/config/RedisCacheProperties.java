package com.mcharolabs.cache.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for the Redis cache, bound from {@code mcharolabs.cache.*}.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
@Getter
@Setter
@ConfigurationProperties(prefix = RedisCacheProperties.PREFIX)
public class RedisCacheProperties {

    public static final String PREFIX = "mcharolabs.cache";

    /** Characters that have a special meaning in Redis glob patterns (used by {@code SCAN MATCH}). */
    private static final String GLOB_CHARACTERS = "*?[]\\";

    /**
     * Namespace put in front of every key, for example {@code my-app} gives {@code my-app:user:42}.
     * Strongly recommended when several applications share one Redis instance.
     */
    private String prefix = "";

    /**
     * TTL in seconds used when an entity's {@code ttlSeconds} is {@code null}.
     * {@code 0} means entries never expire. Negative values are rejected.
     */
    private long defaultTtlSeconds = 3600;

    /** Longest key accepted, prefix included. Protects Redis from oversized keys. */
    private int maxKeyLength = 512;

    /**
     * Whether {@code CacheService.clear()} may run when no prefix is set. With no prefix, clear
     * would delete every key in the Redis database, including keys owned by other applications,
     * so it is refused unless this is set to {@code true}.
     */
    private boolean allowClearWithoutPrefix = false;

    /**
     * Fails fast on settings that would be unsafe at runtime.
     *
     * @throws IllegalStateException if a setting is invalid
     */
    public void validate() {
        if (defaultTtlSeconds < 0) {
            throw new IllegalStateException(PREFIX + ".default-ttl-seconds must be 0 or greater, was " + defaultTtlSeconds);
        }
        if (maxKeyLength < 1) {
            throw new IllegalStateException(PREFIX + ".max-key-length must be at least 1, was " + maxKeyLength);
        }
        if (hasPrefix()) {
            for (char c : prefix.toCharArray()) {
                if (GLOB_CHARACTERS.indexOf(c) >= 0 || Character.isWhitespace(c) || Character.isISOControl(c)) {
                    throw new IllegalStateException(PREFIX + ".prefix must not contain whitespace, control "
                            + "characters or any of " + GLOB_CHARACTERS + ", was '" + prefix + "'");
                }
            }
        }
    }

    public boolean hasPrefix() {
        return prefix != null && !prefix.isBlank();
    }
}
