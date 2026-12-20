package com.mcharolabs.cache.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mcharolabs.cache.config.RedisCacheProperties;
import com.mcharolabs.cache.exception.CacheSerializationException;
import com.mcharolabs.cache.exception.InvalidCacheKeyException;
import com.mcharolabs.cache.support.sample.UserSession;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class RedisCacheServiceTests {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private RedisCacheProperties properties;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        properties = new RedisCacheProperties();
        properties.setPrefix("app");
    }

    private RedisCacheService service() {
        return new RedisCacheService(redis, properties);
    }

    @Test
    void setAppliesPrefixAndDefaultTtl() {
        UserSession session = UserSession.builder().userId("42").build();

        service().set("session:1", session);

        verify(ops).set(eq("app:session:1"), anyString(), eq(Duration.ofSeconds(3600)));
        assertThat(session.getCreatedAt()).isNotNull();
        assertThat(session.getUpdatedAt()).isNotNull();
    }

    @Test
    void setUsesEntityTtlAndZeroMeansNoExpiry() {
        service().set("a", UserSession.builder().ttlSeconds(30L).build());
        verify(ops).set(eq("app:a"), anyString(), eq(Duration.ofSeconds(30)));

        service().set("b", UserSession.builder().ttlSeconds(0L).build());
        verify(ops).set(eq("app:b"), anyString());
    }

    @Test
    void setRejectsNegativeTtlAndNullValue() {
        assertThatThrownBy(() -> service().set("a", UserSession.builder().ttlSeconds(-5L).build()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service().set("a", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void setKeepsOriginalCreatedAt() {
        RedisCacheService service = service();
        UserSession first = UserSession.builder().userId("42").build();
        service.set("s", first);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(ops).set(eq("app:s"), json.capture(), any(Duration.class));
        Instant originalCreatedAt = first.getCreatedAt();

        when(ops.get("app:s")).thenReturn(json.getValue());
        UserSession second = UserSession.builder().userId("42").createdAt(Instant.now().plusSeconds(999)).build();
        service.set("s", second);

        assertThat(second.getCreatedAt()).isEqualTo(originalCreatedAt);
    }

    @Test
    void setOverwritesUnreadableExistingEntry() {
        when(ops.get("app:s")).thenReturn("not json");
        UserSession session = new UserSession();

        service().set("s", session);

        assertThat(session.getCreatedAt()).isNotNull();
    }

    @Test
    void getRoundTripsAndIgnoresUnknownFields() {
        when(ops.get("app:s")).thenReturn("{\"userId\":\"42\",\"removedField\":true,\"createdAt\":\"2026-01-01T00:00:00Z\"}");

        UserSession session = service().get("s", UserSession.class).orElseThrow();

        assertThat(session.getUserId()).isEqualTo("42");
        assertThat(session.getCreatedAt()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void readsEntriesWrittenByVersion0_0_x() {
        // Jackson 2 with jsr310 wrote Instants as decimal epoch seconds
        when(ops.get("app:s")).thenReturn("{\"userId\":\"42\",\"ttlSeconds\":null,\"createdAt\":1767225600.123000000}");

        UserSession session = service().get("s", UserSession.class).orElseThrow();

        assertThat(session.getCreatedAt()).isEqualTo(Instant.parse("2026-01-01T00:00:00.123Z"));
    }

    @Test
    void getWrapsMalformedJsonWithoutLeakingIt() {
        when(ops.get("app:s")).thenReturn("{secret-token");

        assertThatThrownBy(() -> service().get("s", UserSession.class))
                .isInstanceOf(CacheSerializationException.class)
                .hasMessageNotContaining("secret-token");
    }

    @Test
    void getReturnsEmptyForMissingKey() {
        assertThat(service().get("missing", UserSession.class)).isEmpty();
    }

    @Test
    void rejectsInvalidKeys() {
        RedisCacheService service = service();
        assertThatThrownBy(() -> service.get(null, UserSession.class)).isInstanceOf(InvalidCacheKeyException.class);
        assertThatThrownBy(() -> service.get(" ", UserSession.class)).isInstanceOf(InvalidCacheKeyException.class);
        assertThatThrownBy(() -> service.get("a b", UserSession.class)).isInstanceOf(InvalidCacheKeyException.class);
        assertThatThrownBy(() -> service.get("a\r\nFLUSHALL", UserSession.class)).isInstanceOf(InvalidCacheKeyException.class);
        assertThatThrownBy(() -> service.get("k".repeat(600), UserSession.class)).isInstanceOf(InvalidCacheKeyException.class);
    }

    @Test
    void deleteAndExistsUsePrefixedKey() {
        when(redis.delete("app:k")).thenReturn(true);
        when(redis.hasKey("app:k")).thenReturn(true);

        assertThat(service().delete("k")).isTrue();
        assertThat(service().exists("k")).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void clearScansOnlyThePrefixAndNeverUsesKeys() {
        Cursor<String> cursor = mock(Cursor.class);
        when(cursor.hasNext()).thenReturn(true, true, false);
        when(cursor.next()).thenReturn("app:a", "app:b");
        when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(redis.unlink(any(java.util.Collection.class))).thenReturn(2L);

        assertThat(service().clear()).isEqualTo(2);

        ArgumentCaptor<ScanOptions> options = ArgumentCaptor.forClass(ScanOptions.class);
        verify(redis).scan(options.capture());
        assertThat(options.getValue().getPattern()).isEqualTo("app:*");
        verify(redis).unlink(List.of("app:a", "app:b"));
        verify(redis, never()).keys(anyString());
        verify(cursor).close();
    }

    @Test
    void clearWithoutPrefixIsRefusedByDefault() {
        properties.setPrefix("");

        assertThatThrownBy(() -> service().clear()).isInstanceOf(IllegalStateException.class);
        verify(redis, never()).scan(any(ScanOptions.class));
    }
}
