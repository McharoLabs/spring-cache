package com.mcharolabs.cache.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.mcharolabs.cache.repository.support.EnableCacheRepositories;
import com.mcharolabs.cache.service.CacheService;
import com.mcharolabs.cache.support.sample.UserSession;
import com.mcharolabs.cache.support.sample.UserSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;

/**
 * End-to-end test against a real Redis. Uses Docker through Testcontainers, or an existing Redis when
 * {@code -Dit.redis.host=...} (and optionally {@code -Dit.redis.port}) is given. Skipped otherwise.
 */
@EnabledIf(value = "canRun", disabledReason = "Docker is not available and -Dit.redis.host is not set")
@SpringBootTest(classes = RedisCacheIntegrationTests.App.class, properties = "mcharolabs.cache.prefix=it-test")
class RedisCacheIntegrationTests {

    private static final String HOST_OVERRIDE = System.getProperty("it.redis.host");
    private static GenericContainer<?> redis;

    @Configuration
    @EnableAutoConfiguration
    @EnableCacheRepositories(basePackages = "com.mcharolabs.cache.support.sample")
    static class App {
    }

    @DynamicPropertySource
    @SuppressWarnings("resource")
    static void redisProperties(DynamicPropertyRegistry registry) {
        if (HOST_OVERRIDE != null) {
            registry.add("spring.data.redis.host", () -> HOST_OVERRIDE);
            registry.add("spring.data.redis.port", () -> System.getProperty("it.redis.port", "6379"));
            return;
        }
        if (redis == null) {
            redis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);
            redis.start();
        }
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    static boolean canRun() {
        return HOST_OVERRIDE != null || isDockerAvailable();
    }

    private static boolean isDockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Autowired
    private UserSessionRepository repository;

    @Autowired
    private CacheService cacheService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void clean() {
        cacheService.clear();
    }

    @Test
    void storesJsonUnderPrefixedKeyWithTtl() {
        repository.save("abc", UserSession.builder().userId("42").ttlSeconds(120L).build());

        assertThat(redisTemplate.opsForValue().get("it-test:session:abc")).contains("\"userId\":\"42\"");
        assertThat(redisTemplate.getExpire("it-test:session:abc")).isBetween(1L, 120L);
        assertThat(repository.findById("abc")).get().extracting(UserSession::getUserId).isEqualTo("42");
    }

    @Test
    void updatePreservesCreatedAt() {
        UserSession first = repository.save("abc", UserSession.builder().userId("42").build());
        UserSession second = repository.save("abc", UserSession.builder().userId("43").build());

        assertThat(second.getCreatedAt()).isEqualTo(first.getCreatedAt());
        assertThat(repository.findById("abc").orElseThrow().getCreatedAt()).isEqualTo(first.getCreatedAt());
    }

    @Test
    void clearRemovesOnlyPrefixedKeys() {
        redisTemplate.opsForValue().set("other-app:key", "keep me");
        for (int i = 0; i < 1200; i++) {
            repository.save("s" + i, new UserSession());
        }

        assertThat(cacheService.clear()).isEqualTo(1200);
        assertThat(redisTemplate.hasKey("other-app:key")).isTrue();
        redisTemplate.delete("other-app:key");
    }
}
