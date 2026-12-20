package com.mcharolabs.cache.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Base class for every object stored through this library.
 *
 * <p>Extend it with your own fields, for example {@code class UserSession extends CacheEntity}.
 * {@link #createdAt} and {@link #updatedAt} are managed by the cache on every save, so you never
 * need to set them yourself. {@link #ttlSeconds} is optional: when it is {@code null} the configured
 * {@code mcharolabs.cache.default-ttl-seconds} is used.
 *
 * <p>Unknown JSON properties are ignored on read, so adding or removing fields in a subclass does not
 * break entries that are already in Redis.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public abstract class CacheEntity {

    /** Time to live of this entry in seconds; {@code null} means "use the configured default". */
    private Long ttlSeconds;

    /** When the entry was first written. Preserved across updates of the same key. */
    private Instant createdAt;

    /** When the entry was last written. */
    private Instant updatedAt;

    protected CacheEntity(Long ttlSeconds) {
        this.ttlSeconds = ttlSeconds;
    }
}
