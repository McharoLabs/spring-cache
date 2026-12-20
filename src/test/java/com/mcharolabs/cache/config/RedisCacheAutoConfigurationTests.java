package com.mcharolabs.cache.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.mcharolabs.cache.service.CacheService;
import com.mcharolabs.cache.service.RedisCacheService;
import com.mcharolabs.cache.support.InMemoryCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisCacheAutoConfigurationTests {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RedisCacheAutoConfiguration.class))
            .withBean(StringRedisTemplate.class, () -> new StringRedisTemplate(mock(RedisConnectionFactory.class)));

    @Test
    void registersRedisCacheServiceWithDefaults() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(CacheService.class);
            assertThat(context.getBean(CacheService.class)).isInstanceOf(RedisCacheService.class);
            RedisCacheProperties properties = context.getBean(RedisCacheProperties.class);
            assertThat(properties.getDefaultTtlSeconds()).isEqualTo(3600);
            assertThat(properties.getMaxKeyLength()).isEqualTo(512);
            assertThat(properties.isAllowClearWithoutPrefix()).isFalse();
        });
    }

    @Test
    void bindsProperties() {
        runner.withPropertyValues("mcharolabs.cache.prefix=my-app", "mcharolabs.cache.default-ttl-seconds=60")
                .run(context -> {
                    RedisCacheProperties properties = context.getBean(RedisCacheProperties.class);
                    assertThat(properties.getPrefix()).isEqualTo("my-app");
                    assertThat(properties.getDefaultTtlSeconds()).isEqualTo(60);
                });
    }

    @Test
    void backsOffWhenUserDefinesCacheService() {
        runner.withBean(CacheService.class, InMemoryCacheService::new)
                .run(context -> assertThat(context.getBean(CacheService.class)).isInstanceOf(InMemoryCacheService.class));
    }

    @Test
    void doesNotRegisterAnyJacksonMapperBean() {
        runner.run(context -> {
            assertThat(context).doesNotHaveBean(tools.jackson.databind.ObjectMapper.class);
            assertThat(context).doesNotHaveBean("cacheObjectMapper");
        });
    }

    @Test
    void failsFastOnGlobCharactersInPrefix() {
        runner.withPropertyValues("mcharolabs.cache.prefix=app*")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("prefix must not contain"));
    }

    @Test
    void failsFastOnNegativeDefaultTtl() {
        runner.withPropertyValues("mcharolabs.cache.default-ttl-seconds=-1")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("default-ttl-seconds"));
    }

    @Test
    void skipsCacheServiceWithoutRedis() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(RedisCacheAutoConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(CacheService.class));
    }
}
