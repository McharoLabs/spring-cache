package com.mcharolabs.cache.repository;

import com.mcharolabs.cache.model.CacheEntity;
import java.util.Optional;

/**
 * Declare an interface that extends this one and a Redis-backed implementation is created for you.
 *
 * <pre>{@code
 * public interface UserSessionRepository extends CacheRepository<String, UserSession> {
 *     @Override
 *     default String getKey(String sessionId) {
 *         return "session:" + sessionId;
 *     }
 * }
 * }</pre>
 *
 * <p>Overriding {@link #getKey(Object)} is optional. Without it, keys look like
 * {@code UserSession:<id>} (the entity's simple class name, a colon and the id).
 *
 * @param <ID> the id type; its {@code toString()} becomes part of the key
 * @param <T>  the stored entity type
 * @author godfrey.steven
 * @since 0.1.0
 */
public interface CacheRepository<ID, T extends CacheEntity> {

    /** Builds the cache key (without the global prefix) for an id. */
    String getKey(ID id);

    /** Stores {@code value} under {@code id} and returns it with its timestamps set. */
    T save(ID id, T value);

    Optional<T> findById(ID id);

    /** @return {@code true} if an entry was deleted */
    boolean deleteById(ID id);

    boolean existsById(ID id);
}
