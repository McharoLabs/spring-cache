package com.mcharolabs.cache.service;

import com.mcharolabs.cache.config.RedisCacheProperties;
import com.mcharolabs.cache.exception.CacheSerializationException;
import com.mcharolabs.cache.exception.InvalidCacheKeyException;
import com.mcharolabs.cache.model.CacheEntity;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link CacheService} backed by Redis, storing each entity as a JSON string.
 *
 * <p>The JSON mapper is private to this class on purpose: it is not registered as a Spring bean, so
 * it never replaces or changes the application's own Jackson configuration. Polymorphic ("default")
 * typing is never enabled, so stored JSON cannot choose which Java class gets instantiated.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
public class RedisCacheService implements CacheService {

    private static final Logger log = LoggerFactory.getLogger(RedisCacheService.class);
    private static final int SCAN_BATCH_SIZE = 500;

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;
    private final RedisCacheProperties properties;

    public RedisCacheService(StringRedisTemplate redisTemplate, RedisCacheProperties properties) {
        this(redisTemplate, JsonMapper.builder().build(), properties);
    }

    public RedisCacheService(StringRedisTemplate redisTemplate, JsonMapper jsonMapper, RedisCacheProperties properties) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate must not be null");
        this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        properties.validate();
    }

    @Override
    public <T extends CacheEntity> Optional<T> get(String key, Class<T> type) {
        Objects.requireNonNull(type, "type must not be null");
        String json = redisTemplate.opsForValue().get(fullKey(key));
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(jsonMapper.readValue(json, type));
        } catch (JacksonException e) {
            throw new CacheSerializationException(
                    "Failed to read cached value for key '" + key + "' as " + type.getName(), e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends CacheEntity> T set(String key, T value) {
        if (value == null) {
            throw new IllegalArgumentException("value must not be null");
        }
        String fullKey = fullKey(key);
        Duration ttl = resolveTtl(value);
        Instant now = Instant.now();

        Instant createdAt = readExistingCreatedAt(key, (Class<T>) value.getClass());
        if (createdAt == null) {
            createdAt = value.getCreatedAt() != null ? value.getCreatedAt() : now;
        }
        value.setCreatedAt(createdAt);
        value.setUpdatedAt(now);

        String json;
        try {
            json = jsonMapper.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new CacheSerializationException("Failed to write cached value for key '" + key + "'", e);
        }

        if (ttl.isZero()) {
            redisTemplate.opsForValue().set(fullKey, json);
        } else {
            redisTemplate.opsForValue().set(fullKey, json, ttl);
        }
        return value;
    }

    @Override
    public boolean delete(String key) {
        return Boolean.TRUE.equals(redisTemplate.delete(fullKey(key)));
    }

    @Override
    public boolean exists(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(fullKey(key)));
    }

    @Override
    public long clear() {
        String pattern;
        if (properties.hasPrefix()) {
            pattern = normalizedPrefix() + "*";
        } else if (properties.isAllowClearWithoutPrefix()) {
            pattern = "*";
        } else {
            throw new IllegalStateException("Refusing to clear the whole Redis database: set "
                    + RedisCacheProperties.PREFIX + ".prefix, or set "
                    + RedisCacheProperties.PREFIX + ".allow-clear-without-prefix=true if that is really intended");
        }

        long deleted = 0;
        ScanOptions options = ScanOptions.scanOptions().match(pattern).count(SCAN_BATCH_SIZE).build();
        List<String> batch = new ArrayList<>(SCAN_BATCH_SIZE);
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() >= SCAN_BATCH_SIZE) {
                    deleted += unlink(batch);
                }
            }
        }
        deleted += unlink(batch);
        log.debug("Cleared {} cache keys matching '{}'", deleted, pattern);
        return deleted;
    }

    private long unlink(List<String> keys) {
        if (keys.isEmpty()) {
            return 0;
        }
        Long removed = redisTemplate.unlink(List.copyOf(keys));
        keys.clear();
        return removed != null ? removed : 0;
    }

    private Duration resolveTtl(CacheEntity value) {
        long seconds = value.getTtlSeconds() != null ? value.getTtlSeconds() : properties.getDefaultTtlSeconds();
        if (seconds < 0) {
            throw new IllegalArgumentException("ttlSeconds must be 0 (no expiry) or greater, was " + seconds);
        }
        return Duration.ofSeconds(seconds);
    }

    /**
     * Returns the createdAt of the entry already stored under {@code key}, or {@code null}. An entry
     * that can no longer be read (for example after a class change) is simply overwritten.
     */
    private <T extends CacheEntity> Instant readExistingCreatedAt(String key, Class<T> type) {
        try {
            return get(key, type).map(CacheEntity::getCreatedAt).orElse(null);
        } catch (CacheSerializationException e) {
            log.warn("Existing cache entry for key '{}' is unreadable and will be overwritten", key);
            return null;
        }
    }

    private String fullKey(String key) {
        validateKey(key);
        String fullKey = properties.hasPrefix() ? normalizedPrefix() + key : key;
        if (fullKey.length() > properties.getMaxKeyLength()) {
            throw new InvalidCacheKeyException("Cache key is longer than " + properties.getMaxKeyLength()
                    + " characters (" + fullKey.length() + ")");
        }
        return fullKey;
    }

    private String normalizedPrefix() {
        String prefix = properties.getPrefix();
        return prefix.endsWith(":") ? prefix : prefix + ":";
    }

    private static void validateKey(String key) {
        if (key == null || key.isBlank()) {
            throw new InvalidCacheKeyException("Cache key must not be null or blank");
        }
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                throw new InvalidCacheKeyException("Cache key must not contain whitespace or control characters");
            }
        }
    }
}
